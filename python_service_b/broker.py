from __future__ import annotations

import json
import os
import threading
from dataclasses import dataclass
from typing import Callable

import stomp


Handler = Callable[[str, dict], None]


def is_queue(destination: str) -> bool:
    return destination.startswith("/queue/")


def iso_now() -> str:
    from .engine import now_iso

    return now_iso()


@dataclass
class Subscription:
    id: str
    destination: str
    handler: Handler
    headers: dict


class InMemoryBroker:
    def __init__(self) -> None:
        self.connected = False
        self.subscriptions: dict[str, list[Subscription]] = {}
        self.queue_cursor: dict[str, int] = {}
        self.subscription_seq = 0

    def connect(self) -> dict:
        self.connected = True
        return self.status()

    def send(self, destination: str, body: str | dict, headers: dict | None = None) -> dict:
        if not self.connected:
            raise RuntimeError("In-memory broker is not connected")

        payload = body if isinstance(body, str) else json.dumps(body, ensure_ascii=False)
        recipients = self._resolve_recipients(destination)
        envelope = {
            "destination": destination,
            "headers": dict(headers or {}),
            "body": payload,
            "mode": "memory",
            "sentAt": iso_now(),
        }

        for recipient in recipients:
            threading.Thread(
                target=self._safe_call,
                args=(recipient.handler, payload, envelope),
                daemon=True,
            ).start()

        return {
            "destination": destination,
            "deliveredTo": len(recipients),
            "mode": "memory",
        }

    def subscribe(self, destination: str, handler: Handler, headers: dict | None = None) -> dict:
        if not self.connected:
            raise RuntimeError("In-memory broker is not connected")

        headers = dict(headers or {})
        sub_id = headers.get("id") or f"sub-{self.subscription_seq + 1}"
        self.subscription_seq += 1
        entry = Subscription(id=sub_id, destination=destination, handler=handler, headers=headers)
        self.subscriptions.setdefault(destination, []).append(entry)
        return {"id": sub_id, "unsubscribe": lambda: self.unsubscribe(sub_id)}

    def unsubscribe(self, sub_id: str) -> bool:
        for destination, items in list(self.subscriptions.items()):
            next_items = [item for item in items if item.id != sub_id]
            if len(next_items) != len(items):
                if next_items:
                    self.subscriptions[destination] = next_items
                else:
                    self.subscriptions.pop(destination, None)
                    self.queue_cursor.pop(destination, None)
                return True
        return False

    def _resolve_recipients(self, destination: str) -> list[Subscription]:
        items = self.subscriptions.get(destination, [])
        if not items:
            return []
        if is_queue(destination):
            cursor = self.queue_cursor.get(destination, 0)
            recipient = items[cursor % len(items)]
            self.queue_cursor[destination] = (cursor + 1) % len(items)
            return [recipient]
        return list(items)

    def _safe_call(self, handler: Handler, body: str, envelope: dict) -> None:
        try:
            handler(body, envelope)
        except Exception as exc:  # noqa: BLE001
            print(f"In-memory broker handler failed for {envelope['destination']}: {exc}")

    def close(self) -> None:
        self.connected = False
        self.subscriptions.clear()
        self.queue_cursor.clear()

    def status(self) -> dict:
        subscription_count = sum(len(items) for items in self.subscriptions.values())
        return {
            "mode": "memory",
            "connected": self.connected,
            "subscriptionCount": subscription_count,
            "destinations": list(self.subscriptions.keys()),
        }


class _StompListener(stomp.ConnectionListener):
    def __init__(self, broker: "StompBroker") -> None:
        self.broker = broker

    def on_connected(self, frame) -> None:  # noqa: ANN001
        self.broker.connected = True
        if self.broker._connect_event:
            self.broker._connect_event.set()

    def on_disconnected(self) -> None:
        self.broker.connected = False

    def on_error(self, frame) -> None:  # noqa: ANN001
        message = getattr(frame, "body", None) or "ActiveMQ STOMP returned an error frame"
        if self.broker._connect_error is None:
            self.broker._connect_error = RuntimeError(message)
        self.broker.connected = False
        if self.broker._connect_event:
            self.broker._connect_event.set()

    def on_message(self, frame) -> None:  # noqa: ANN001
        subscription_id = frame.headers.get("subscription")
        subscription = self.broker.subscriptions.get(subscription_id)
        if subscription is None:
            return

        envelope = {
            "destination": frame.headers.get("destination") or subscription.destination,
            "headers": dict(frame.headers),
            "body": frame.body,
            "mode": "stomp",
            "receivedAt": iso_now(),
        }

        threading.Thread(
            target=self.broker._safe_call,
            args=(subscription.handler, frame.body, envelope),
            daemon=True,
        ).start()


class StompBroker:
    def __init__(self, config) -> None:  # noqa: ANN001
        self.host = config.host
        self.port = config.port
        self.login = config.login
        self.passcode = config.passcode
        self.virtual_host = config.virtual_host or "localhost"
        self.connect_timeout_ms = config.connect_timeout_ms or 3000
        self.client_id = f"campus-{os.getpid()}"
        self.connection = None
        self.connected = False
        self.subscriptions: dict[str, Subscription] = {}
        self.subscription_seq = 0
        self._connect_event: threading.Event | None = None
        self._connect_error: Exception | None = None

    def connect(self) -> dict:
        if self.connected:
            return self.status()

        self._connect_event = threading.Event()
        self._connect_error = None
        self.connection = stomp.Connection12(
            host_and_ports=[(self.host, self.port)],
            heartbeats=(0, 0),
            vhost=self.virtual_host,
        )
        self.connection.set_listener("campus-warning", _StompListener(self))
        self.connection.connect(self.login, self.passcode, wait=False)

        if not self._connect_event.wait(self.connect_timeout_ms / 1000):
            self.close()
            raise TimeoutError(f"Timed out connecting to ActiveMQ STOMP at {self.host}:{self.port}")
        if self._connect_error is not None:
            error = self._connect_error
            self.close()
            raise error
        if not self.connected:
            self.close()
            raise RuntimeError("ActiveMQ STOMP connection did not complete")
        return self.status()

    def send(self, destination: str, body: str | dict, headers: dict | None = None) -> dict:
        if not self.connected or self.connection is None:
            raise RuntimeError("ActiveMQ STOMP broker is not connected")

        payload = body if isinstance(body, str) else json.dumps(body, ensure_ascii=False)
        self.connection.send(
            destination=destination,
            body=payload,
            content_type=(headers or {}).get("content-type") or (headers or {}).get("content_type") or "application/json",
            headers={k: v for k, v in dict(headers or {}).items() if k not in {"content-type", "content_type"}},
        )
        return {"destination": destination, "deliveredTo": None, "mode": "stomp"}

    def subscribe(self, destination: str, handler: Handler, headers: dict | None = None) -> dict:
        if not self.connected or self.connection is None:
            raise RuntimeError("ActiveMQ STOMP broker is not connected")

        headers = dict(headers or {})
        sub_id = headers.get("id") or f"sub-{self.subscription_seq + 1}"
        self.subscription_seq += 1
        entry = Subscription(id=sub_id, destination=destination, handler=handler, headers=headers)
        self.subscriptions[sub_id] = entry
        subscribe_headers = {k: str(v) for k, v in headers.items() if k not in {"id", "ack"}}
        self.connection.subscribe(
            destination=destination,
            id=sub_id,
            ack=headers.get("ack") or "auto",
            headers=subscribe_headers,
        )
        return {"id": sub_id, "unsubscribe": lambda: self.unsubscribe(sub_id)}

    def unsubscribe(self, sub_id: str) -> bool:
        if not self.connected or self.connection is None:
            return False
        if sub_id not in self.subscriptions:
            return False
        self.subscriptions.pop(sub_id, None)
        self.connection.unsubscribe(id=sub_id)
        return True

    def _safe_call(self, handler: Handler, body: str, envelope: dict) -> None:
        try:
            handler(body, envelope)
        except Exception as exc:  # noqa: BLE001
            print(f"STOMP broker handler failed for {envelope['destination']}: {exc}")

    def close(self) -> None:
        if self.connection is not None:
            try:
                self.connection.disconnect()
            except Exception:  # noqa: BLE001
                pass
        self.connected = False
        self.subscriptions.clear()
        self.connection = None

    def status(self) -> dict:
        return {
            "mode": "stomp",
            "connected": self.connected,
            "host": self.host,
            "port": self.port,
            "subscriptionCount": len(self.subscriptions),
        }


def create_broker(config) -> dict:  # noqa: ANN001
    mode = str(config.mode or "auto").lower()

    if mode == "memory":
        broker = InMemoryBroker()
        broker.connect()
        return {"broker": broker, "mode": "memory", "note": "memory broker forced by BROKER_MODE=memory"}

    stomp_broker = StompBroker(config)
    try:
        stomp_broker.connect()
        return {
            "broker": stomp_broker,
            "mode": "stomp",
            "note": f"connected to ActiveMQ STOMP at {config.host}:{config.port}",
        }
    except Exception as exc:  # noqa: BLE001
        if mode == "stomp" or not config.fallback_to_memory:
            raise

        broker = InMemoryBroker()
        broker.connect()
        return {
            "broker": broker,
            "mode": "memory",
            "note": f"fallback to memory broker because ActiveMQ STOMP connect failed: {exc}",
        }
