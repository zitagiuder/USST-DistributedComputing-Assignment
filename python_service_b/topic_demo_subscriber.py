from __future__ import annotations

import argparse
import json
import signal
import sys
import threading
import time

from .broker import create_broker
from .config import load_config
from .engine import now_iso, parse_json_payload

TOPIC_DESTINATION = "/topic/campus.sensor.alerts"

SUBSCRIBERS = {
    "sms": {
        "label": "短信订阅者",
        "action": "发送全校预警短信",
    },
    "gate": {
        "label": "闸机订阅者",
        "action": "控制闸机打开疏散通道",
    },
}


def build_action(role: str, event: dict) -> str:
    subscriber = SUBSCRIBERS[role]
    location = event.get("location") or "未知地点"
    event_type = event.get("eventType") or event.get("type") or "unknown"
    return f"{subscriber['action']}: event={event.get('id', '-')} type={event_type} location={location}"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Subscribe to a campus alert topic and execute one demo action.")
    parser.add_argument("role", choices=sorted(SUBSCRIBERS.keys()), help="Subscriber role")
    parser.add_argument("--destination", default=TOPIC_DESTINATION, help="Topic destination")
    args = parser.parse_args(sys.argv[1:] if argv is None else argv)

    config = load_config()
    broker_info = create_broker(config.broker)
    broker = broker_info["broker"]
    stop_event = threading.Event()
    subscriber = SUBSCRIBERS[args.role]

    def handle_message(body: str, envelope: dict) -> None:
        received_at = now_iso()
        event = parse_json_payload(body, "topic sensor event")
        action = build_action(args.role, event)
        record = {
            "at": received_at,
            "subscriber": args.role,
            "subscriberLabel": subscriber["label"],
            "destination": envelope.get("destination") or args.destination,
            "eventId": event.get("id"),
            "eventType": event.get("eventType") or event.get("type"),
            "sensorId": event.get("sensorId"),
            "action": action,
        }
        print(json.dumps(record, ensure_ascii=False), flush=True)

    broker.subscribe(
        args.destination,
        handle_message,
        {"id": f"topic-demo-{args.role}", "ack": "auto"},
    )

    print(
        f"[{subscriber['label']}] subscribed destination={args.destination} broker={broker_info['mode']}",
        flush=True,
    )

    def stop(_signum, _frame) -> None:  # noqa: ANN001
        stop_event.set()

    signal.signal(signal.SIGTERM, stop)
    signal.signal(signal.SIGINT, stop)

    try:
        while not stop_event.is_set():
            time.sleep(0.2)
    finally:
        broker.close()

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
