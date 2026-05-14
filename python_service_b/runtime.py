from __future__ import annotations

import json
import os
import socket
import threading
import time
from datetime import datetime

from .broker import create_broker
from .config import AppConfig
from .engine import build_demo_events, build_emergency_notice, evaluate_sensor_event, normalize_sensor_event, parse_json_payload
from .engine import now_iso
from .engine import create_id
from .store import InMemoryStore

QUEUE_DESTINATION = "/queue/campus.sensor.alerts"
SENSOR_TOPIC_DESTINATION = "/topic/campus.sensor.alerts"
TOPIC_DESTINATION = "/topic/campus.emergency.actions"

DEPARTMENTS = [
    {"name": "security", "label": "保卫处", "delay_ms": 240},
    {"name": "medical", "label": "医务室", "delay_ms": 420},
    {"name": "communications", "label": "通知中心", "delay_ms": 300},
]

TOPIC_ACTION_SUBSCRIBERS = [
    {"name": "sms", "label": "短信订阅者", "action": "发送全校预警短信", "delay_ms": 180},
    {"name": "gate", "label": "闸机订阅者", "action": "控制闸机打开疏散通道", "delay_ms": 260},
]


class CampusRuntime:
    def __init__(self, config: AppConfig) -> None:
        self.config = config
        self.store = InMemoryStore()
        self.broker_info = None
        self.broker = None
        self.started_at = now_iso()
        self.processor_id = config.processor_id
        self.processor_host = socket.gethostname()
        self.processor_pid = os.getpid()
        self._pending_jobs = 0
        self._pending_condition = threading.Condition()

    def start(self) -> dict:
        self.broker_info = create_broker(self.config.broker)
        self.broker = self.broker_info["broker"]

        self.broker.subscribe(
            QUEUE_DESTINATION,
            self._track_job(self._handle_sensor_message),
            {
                "id": f"warning-center-{self.processor_id}",
                "ack": "auto",
                "activemq.prefetchSize": str(self.config.broker.queue_prefetch_size),
            },
        )

        for department in DEPARTMENTS:
            self.broker.subscribe(
                TOPIC_DESTINATION,
                self._track_job(self._make_department_handler(department)),
                {"id": f"department-{department['name']}-{self.processor_id}", "ack": "auto"},
            )

        for subscriber in TOPIC_ACTION_SUBSCRIBERS:
            self.broker.subscribe(
                SENSOR_TOPIC_DESTINATION,
                self._track_job(self._make_topic_action_handler(subscriber)),
                {"id": f"topic-action-{subscriber['name']}-{self.processor_id}", "ack": "auto"},
            )

        print(
            f"[{self.processor_id}] started warning processor "
            f"pid={self.processor_pid} broker={self.broker_info['mode']} "
            f"queue={QUEUE_DESTINATION} prefetch={self.config.broker.queue_prefetch_size}",
            flush=True,
        )
        return self.get_status()

    def _processor_fields(self) -> dict:
        return {
            "processorId": self.processor_id,
            "processorHost": self.processor_host,
            "processorPid": self.processor_pid,
        }

    def _track_job(self, handler):
        def wrapped(body: str, envelope: dict) -> None:
            with self._pending_condition:
                self._pending_jobs += 1
            try:
                handler(body, envelope)
            finally:
                with self._pending_condition:
                    self._pending_jobs -= 1
                    if self._pending_jobs <= 0:
                        self._pending_jobs = 0
                        self._pending_condition.notify_all()

        return wrapped

    def _make_department_handler(self, department: dict):
        def handler(body: str, envelope: dict) -> None:
            notice = parse_json_payload(body, "emergency notice")
            if not notice.get("targetDepartments") or department["name"] not in notice["targetDepartments"]:
                return

            started = now_iso()
            self.store.record_broker_message(
                {
                    **self._processor_fields(),
                    "direction": "in",
                    "destination": TOPIC_DESTINATION,
                    "messageType": "emergency_notice",
                    "refId": notice["id"],
                    "department": department["name"],
                    "channel": self.broker_info["mode"],
                    "at": started,
                    "status": "received",
                }
            )

            time.sleep(department["delay_ms"] / 1000)

            finished = now_iso()
            action_text = notice.get("actions", {}).get(department["name"]) or f"{department['label']}执行对应预案。"
            started_dt = datetime.fromisoformat(started.replace("Z", "+00:00"))
            finished_dt = datetime.fromisoformat(finished.replace("Z", "+00:00"))
            self.store.record_department_action(
                {
                    **self._processor_fields(),
                    "id": create_id("act"),
                    "department": department["name"],
                    "departmentLabel": department["label"],
                    "commandId": notice["id"],
                    "sourceEventId": notice["sourceEventId"],
                    "eventType": notice["eventType"],
                    "severity": notice["severity"],
                    "action": action_text,
                    "status": "done",
                    "startedAt": started,
                    "finishedAt": finished,
                    "durationMs": int((finished_dt - started_dt).total_seconds() * 1000),
                }
            )

        return handler

    def _make_topic_action_handler(self, subscriber: dict):
        def handler(body: str, envelope: dict) -> None:
            started = now_iso()
            event = parse_json_payload(body, "topic sensor event")
            event_type = event.get("eventType") or event.get("type") or "unknown"
            location = event.get("location") or "未知地点"
            action_text = f"{subscriber['action']}: {location} / {event_type}"

            self.store.record_broker_message(
                {
                    **self._processor_fields(),
                    "direction": "in",
                    "destination": SENSOR_TOPIC_DESTINATION,
                    "messageType": "sensor_topic_event",
                    "refId": event.get("id"),
                    "subscriber": subscriber["name"],
                    "channel": self.broker_info["mode"],
                    "at": started,
                    "status": "received",
                }
            )

            time.sleep(subscriber["delay_ms"] / 1000)

            finished = now_iso()
            started_dt = datetime.fromisoformat(started.replace("Z", "+00:00"))
            finished_dt = datetime.fromisoformat(finished.replace("Z", "+00:00"))
            record = {
                **self._processor_fields(),
                "id": create_id("topic_act"),
                "subscriber": subscriber["name"],
                "subscriberLabel": subscriber["label"],
                "sourceEventId": event.get("id"),
                "sensorId": event.get("sensorId"),
                "eventType": event_type,
                "location": location,
                "destination": SENSOR_TOPIC_DESTINATION,
                "action": action_text,
                "status": "done",
                "startedAt": started,
                "finishedAt": finished,
                "durationMs": int((finished_dt - started_dt).total_seconds() * 1000),
            }
            self.store.record_topic_action(record)
            print(
                f"[{self.processor_id}] topic subscriber={subscriber['name']} "
                f"event={event.get('id')} action={subscriber['action']}",
                flush=True,
            )

        return handler

    def _publish_decision(self, event: dict, decision: dict, receive_at: str) -> None:
        notice = build_emergency_notice(event, decision)
        outbound = {
            **self._processor_fields(),
            "direction": "out",
            "destination": TOPIC_DESTINATION,
            "messageType": "emergency_notice",
            "refId": notice["id"],
            "sourceEventId": event["id"],
            "channel": self.broker_info["mode"],
            "at": now_iso(),
            "status": "sent",
        }

        try:
            self.broker.send(TOPIC_DESTINATION, json.dumps(notice, ensure_ascii=False), {"content-type": "application/json"})
            decision["broadcasted"] = True
            decision["emergencyNoticeId"] = notice["id"]
        except Exception as exc:  # noqa: BLE001
            outbound["status"] = "failed"
            outbound["error"] = str(exc)
            decision["broadcastError"] = str(exc)
            raise
        finally:
            self.store.record_broker_message(outbound)
            self.store.record_warning_decision({**decision, "receivedAt": receive_at})

    def _handle_sensor_message(self, body: str, envelope: dict) -> None:
        receive_at = now_iso()
        event = parse_json_payload(body, "sensor event")
        decision_result = evaluate_sensor_event(event)
        decision = {
            **self._processor_fields(),
            "id": create_id("dec"),
            "sourceEventId": event["id"],
            "sensorId": event["sensorId"],
            "eventType": decision_result["eventType"],
            "severity": decision_result["severity"],
            "title": decision_result["title"],
            "summary": decision_result["summary"],
            "targetDepartments": decision_result["targetDepartments"],
            "actions": decision_result["actions"],
            "shouldBroadcast": decision_result["shouldBroadcast"],
            "broadcasted": False,
            "emergencyNoticeId": None,
        }

        self.store.record_broker_message(
            {
                **self._processor_fields(),
                "direction": "in",
                "destination": QUEUE_DESTINATION,
                "messageType": "sensor_event",
                "refId": event["id"],
                "channel": self.broker_info["mode"],
                "at": receive_at,
                "status": "received",
            }
        )
        self.store.record_sensor_event(
            {
                **self._processor_fields(),
                **event,
                "receivedAt": receive_at,
                "queueDestination": QUEUE_DESTINATION,
                "previewSeverity": decision_result["severity"],
                "previewDepartments": decision_result["targetDepartments"],
                "status": "received",
            }
        )

        print(
            f"[{self.processor_id}] handled event={event['id']} "
            f"type={decision_result['eventType']} severity={decision_result['severity']}",
            flush=True,
        )

        if decision["shouldBroadcast"]:
            self._publish_decision(event, decision, receive_at)
        else:
            self.store.record_warning_decision({**decision, "receivedAt": receive_at})

    def submit_sensor_event(self, input_data: dict) -> dict:
        event = normalize_sensor_event(input_data)
        preview = evaluate_sensor_event(event)
        submitted_at = now_iso()
        event_record = {
            **event,
            "submittedByProcessorId": self.processor_id,
            "submittedByProcessorHost": self.processor_host,
            "submittedByProcessorPid": self.processor_pid,
            "acceptedAt": submitted_at,
            "queueDestination": QUEUE_DESTINATION,
            "previewSeverity": preview["severity"],
            "previewDepartments": preview["targetDepartments"],
            "status": "queued",
        }
        outbound = {
            **self._processor_fields(),
            "direction": "out",
            "destination": QUEUE_DESTINATION,
            "messageType": "sensor_event",
            "refId": event["id"],
            "channel": self.broker_info["mode"],
            "at": submitted_at,
            "status": "sent",
        }

        try:
            self.broker.send(QUEUE_DESTINATION, json.dumps(event, ensure_ascii=False), {"content-type": "application/json"})
            return {
                "accepted": True,
                "eventId": event["id"],
                "queue": QUEUE_DESTINATION,
                "brokerMode": self.broker_info["mode"],
                "submittedByProcessorId": self.processor_id,
                "previewSeverity": preview["severity"],
                "previewDepartments": preview["targetDepartments"],
            }
        except Exception as exc:  # noqa: BLE001
            event_record["status"] = "queue_failed"
            event_record["error"] = str(exc)
            outbound["status"] = "failed"
            outbound["error"] = str(exc)
            raise
        finally:
            self.store.record_sensor_event(event_record)
            self.store.record_broker_message(outbound)

    def submit_topic_demo_event(self, input_data: dict) -> dict:
        event = normalize_sensor_event(input_data)
        submitted_at = now_iso()
        outbound = {
            **self._processor_fields(),
            "direction": "out",
            "destination": SENSOR_TOPIC_DESTINATION,
            "messageType": "sensor_topic_event",
            "refId": event["id"],
            "channel": self.broker_info["mode"],
            "at": submitted_at,
            "status": "sent",
        }

        try:
            self.broker.send(SENSOR_TOPIC_DESTINATION, json.dumps(event, ensure_ascii=False), {"content-type": "application/json"})
            return {
                "accepted": True,
                "eventId": event["id"],
                "topic": SENSOR_TOPIC_DESTINATION,
                "brokerMode": self.broker_info["mode"],
                "expectedActions": [item["name"] for item in TOPIC_ACTION_SUBSCRIBERS],
            }
        except Exception as exc:  # noqa: BLE001
            outbound["status"] = "failed"
            outbound["error"] = str(exc)
            raise
        finally:
            self.store.record_broker_message(outbound)

    def submit_demo_scenario(self, input_data):
        if isinstance(input_data, list):
            accepted = [self.submit_sensor_event(item) for item in input_data]
            return {"scenario": "custom", "accepted": accepted}

        scenario_name = "mixed"
        events = None
        if isinstance(input_data, dict):
            scenario_name = str(input_data.get("scenario") or "mixed")
            events = input_data.get("events")

        events = events if isinstance(events, list) else build_demo_events(scenario_name)
        accepted = [self.submit_sensor_event(item) for item in events]
        return {"scenario": scenario_name, "accepted": accepted}

    def get_status(self) -> dict:
        return {
            "appName": self.config.app_name,
            "processorId": self.processor_id,
            "processor": self._processor_fields(),
            "startedAt": self.started_at,
            "brokerMode": self.broker_info["mode"] if self.broker_info else "unknown",
            "brokerNote": self.broker_info["note"] if self.broker_info else "not started",
            "broker": self.broker.status() if self.broker else {},
            "counts": self.store.counts(),
            "departments": [{"name": item["name"], "label": item["label"]} for item in DEPARTMENTS],
            "topicActionSubscribers": [{"name": item["name"], "label": item["label"]} for item in TOPIC_ACTION_SUBSCRIBERS],
            "queueDestination": QUEUE_DESTINATION,
            "sensorTopicDestination": SENSOR_TOPIC_DESTINATION,
            "topicDestination": TOPIC_DESTINATION,
            "queuePrefetchSize": self.config.broker.queue_prefetch_size,
        }

    def get_snapshot(self) -> dict:
        return {"status": self.get_status(), "store": self.store.snapshot()}

    def wait_for_idle(self, timeout_ms: int = 5000) -> None:
        deadline = time.monotonic() + timeout_ms / 1000
        with self._pending_condition:
            while self._pending_jobs > 0:
                remaining = deadline - time.monotonic()
                if remaining <= 0:
                    raise TimeoutError(f"Timed out waiting for {self._pending_jobs} pending message job(s)")
                self._pending_condition.wait(timeout=remaining)

    def shutdown(self) -> None:
        self.wait_for_idle()
        if self.broker:
            self.broker.close()
