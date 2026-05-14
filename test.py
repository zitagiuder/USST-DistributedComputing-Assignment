#!/usr/bin/env python3
"""Campus alert simulator.

Generates JSON sensor events and sends them to ActiveMQ over STOMP at a
steady rate, defaulting to 50 messages per second.
"""

from __future__ import annotations

import argparse
import json
import os
import random
import socket
import sys
import time
import uuid
from datetime import datetime, timezone


DEFAULT_DESTINATION = "/queue/campus.sensor.alerts"

ALERT_LIBRARY = [
    {
        "eventType": "fire",
        "sensorType": "smoke_detector",
        "sensorPrefix": "FIRE",
        "severityHint": "critical",
        "locations": ["实验楼三层", "宿舍楼A座", "图书馆配电室"],
        "details": ["烟感和温升同时触发", "检测到明火与大量烟雾", "高温传感器持续报警"],
    },
    {
        "eventType": "smoke",
        "sensorType": "smoke_detector",
        "sensorPrefix": "SMK",
        "severityHint": "critical",
        "locations": ["食堂后厨", "综合楼二层", "实训中心走廊"],
        "details": ["烟雾浓度快速上升", "排风系统未能及时排出烟雾", "气味与颗粒物传感器同步异常"],
    },
    {
        "eventType": "flood",
        "sensorType": "water_level",
        "sensorPrefix": "FLOOD",
        "severityHint": "critical",
        "locations": ["北校区地下车库", "一号教学楼地下室", "体育馆设备间"],
        "details": ["水位在 30 秒内持续攀升", "排水泵异常但仍有进水", "积水已接近设备底部"],
    },
    {
        "eventType": "power_overload",
        "sensorType": "power_meter",
        "sensorPrefix": "PWR",
        "severityHint": "high",
        "locations": ["图书馆配电室", "实验楼强电间", "体育馆配电柜"],
        "details": ["电流超过安全阈值", "配电负载持续偏高", "局部线路温度快速升高"],
    },
    {
        "eventType": "extreme_weather",
        "sensorType": "weather_station",
        "sensorPrefix": "WEA",
        "severityHint": "high",
        "locations": ["南门广场", "操场看台", "东区宿舍楼顶"],
        "details": ["大风黄色预警", "强降雨伴随雷电活动", "外部天气可能影响校内正常运行"],
    },
    {
        "eventType": "intrusion",
        "sensorType": "camera_ai",
        "sensorPrefix": "SEC",
        "severityHint": "medium",
        "locations": ["北门围栏", "后勤仓库", "实验楼侧门"],
        "details": ["检测到疑似异常闯入", "摄像头识别到陌生移动目标", "门禁区域出现非授权人员"],
    },
]


def env_int(name: str, fallback: int) -> int:
    raw = os.getenv(name)
    if raw is None or raw == "":
        return fallback
    try:
        return int(raw)
    except ValueError:
        return fallback


def iso_now() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")


def build_alert(sequence: int, rng: random.Random) -> dict:
    template = rng.choice(ALERT_LIBRARY)
    location = rng.choice(template["locations"])
    detail = rng.choice(template["details"])
    sensor_index = rng.randint(1, 99)

    return {
        "id": f"evt_{uuid.uuid4().hex}",
        "sequence": sequence,
        "sensorId": f"{template['sensorPrefix']}-{sensor_index:02d}",
        "sensorType": template["sensorType"],
        "location": location,
        "eventType": template["eventType"],
        "severityHint": template["severityHint"],
        "detail": detail,
        "reportedAt": iso_now(),
        "source": "python-alert-simulator",
    }


class StompClient:
    def __init__(
        self,
        host: str,
        port: int,
        login: str,
        passcode: str,
        virtual_host: str = "localhost",
        timeout: float = 5.0,
    ) -> None:
        self.host = host
        self.port = port
        self.login = login
        self.passcode = passcode
        self.virtual_host = virtual_host
        self.timeout = timeout
        self.socket: socket.socket | None = None
        self.buffer = b""

    def connect(self) -> None:
        self.socket = socket.create_connection((self.host, self.port), timeout=self.timeout)
        self.socket.settimeout(self.timeout)
        self._send_frame(
            "CONNECT",
            {
                "accept-version": "1.2",
                "host": self.virtual_host,
                "login": self.login,
                "passcode": self.passcode,
                "heart-beat": "0,0",
            },
            b"",
        )
        frame = self._read_frame()
        if frame["command"] != "CONNECTED":
            raise RuntimeError(f"Unexpected STOMP response: {frame['command']}")

    def subscribe(self, destination: str, subscription_id: str = "probe-consumer") -> None:
        self._send_frame(
            "SUBSCRIBE",
            {
                "id": subscription_id,
                "destination": destination,
                "ack": "auto",
            },
            b"",
        )

    def send_json(self, destination: str, payload: str) -> None:
        body = payload.encode("utf-8")
        self._send_frame(
            "SEND",
            {
                "destination": destination,
                "content-type": "application/json; charset=utf-8",
                "content-length": str(len(body)),
            },
            body,
        )

    def close(self) -> None:
        if self.socket is None:
            return
        try:
            self._send_frame("DISCONNECT", {}, b"")
        except OSError:
            pass
        try:
            self.socket.close()
        finally:
            self.socket = None

    def _send_frame(self, command: str, headers: dict[str, str], body: bytes) -> None:
        if self.socket is None:
            raise RuntimeError("STOMP socket is not connected")

        lines = [command.encode("utf-8")]
        for key, value in headers.items():
            lines.append(f"{key}:{value}".encode("utf-8"))

        frame = b"\n".join(lines) + b"\n\n" + body + b"\x00"
        self.socket.sendall(frame)

    def _read_frame(self, timeout: float | None = None) -> dict:
        deadline = time.monotonic() + (self.timeout if timeout is None else timeout)

        while True:
            null_index = self.buffer.find(b"\x00")
            if null_index >= 0:
                raw = self.buffer[:null_index]
                self.buffer = self.buffer[null_index + 1 :]
                text = raw.decode("utf-8", errors="replace").lstrip("\n")
                if not text.strip():
                    continue
                return self._decode_frame(text)

            remaining = deadline - time.monotonic()
            if remaining <= 0:
                raise TimeoutError("Timed out waiting for STOMP response")

            if self.socket is None:
                raise RuntimeError("STOMP socket is not connected")

            self.socket.settimeout(remaining)
            chunk = self.socket.recv(4096)
            if not chunk:
                raise ConnectionError("STOMP connection closed by broker")
            if chunk in (b"\n", b"\r\n"):
                continue
            self.buffer += chunk

    def recv_message(self, timeout: float | None = None) -> dict:
        deadline = time.monotonic() + (self.timeout if timeout is None else timeout)
        while True:
            remaining = deadline - time.monotonic()
            if remaining <= 0:
                raise TimeoutError("Timed out waiting for a STOMP message")
            frame = self._read_frame(timeout=remaining)
            if frame["command"] == "MESSAGE":
                return frame

    @staticmethod
    def _decode_frame(text: str) -> dict:
        separator = text.find("\n\n")
        header_block = text if separator < 0 else text[:separator]
        body = "" if separator < 0 else text[separator + 2 :]
        lines = header_block.split("\n")
        command = lines[0].strip()
        headers: dict[str, str] = {}
        for line in lines[1:]:
            if not line:
                continue
            if ":" not in line:
                continue
            key, value = line.split(":", 1)
            headers[key] = value
        return {"command": command, "headers": headers, "body": body}


def pace(start_time: float, sent: int, rate: float) -> None:
    target_time = start_time + sent / rate
    delay = target_time - time.perf_counter()
    if delay > 0:
        time.sleep(delay)


def parse_args(argv: list[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Send campus alert JSON messages at a fixed rate.")
    parser.add_argument("--host", default=os.getenv("BROKER_HOST", "10.100.164.32"), help="ActiveMQ host")
    parser.add_argument("--port", type=int, default=env_int("BROKER_PORT", 61613), help="ActiveMQ STOMP port")
    parser.add_argument("--login", default=os.getenv("BROKER_LOGIN", "admin"), help="STOMP login")
    parser.add_argument("--passcode", default=os.getenv("BROKER_PASSCODE", "admin"), help="STOMP passcode")
    parser.add_argument("--virtual-host", default=os.getenv("BROKER_VHOST", "localhost"), help="STOMP virtual host")
    parser.add_argument(
        "--destination",
        default=os.getenv("ALERT_QUEUE", DEFAULT_DESTINATION),
        help="STOMP destination, for example /queue/campus.sensor.alerts or /topic/campus.sensor.alerts",
    )
    parser.add_argument("--rate", type=float, default=50.0, help="Messages per second")
    parser.add_argument("--count", type=int, default=0, help="Total messages to send, 0 means unlimited")
    parser.add_argument("--duration", type=float, default=0.0, help="Stop after N seconds, 0 means unlimited")
    parser.add_argument("--seed", type=int, default=None, help="Random seed for repeatable runs")
    parser.add_argument("--progress-every", type=int, default=50, help="Progress print interval")
    parser.add_argument("--dry-run", action="store_true", help="Print JSON instead of connecting to ActiveMQ")
    parser.add_argument(
        "--probe-once",
        action="store_true",
        help="Subscribe to the destination and wait for a single message",
    )
    parser.add_argument("--probe-timeout", type=float, default=15.0, help="Seconds to wait for --probe-once")
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(sys.argv[1:] if argv is None else argv)
    if args.rate <= 0:
        raise SystemExit("--rate must be greater than 0")
    if args.dry_run and args.probe_once:
        raise SystemExit("--dry-run cannot be combined with --probe-once")

    rng = random.Random(args.seed)
    client: StompClient | None = None

    if args.dry_run:
        print(
            f"[dry-run] target={args.destination} rate={args.rate:.1f}/s count={args.count or 'unlimited'}",
            file=sys.stderr,
        )
    else:
        client = StompClient(
            host=args.host,
            port=args.port,
            login=args.login,
            passcode=args.passcode,
            virtual_host=args.virtual_host,
        )
        client.connect()
        print(
            f"Connected to ActiveMQ at {args.host}:{args.port}, sending to {args.destination}",
            file=sys.stderr,
        )

    if args.probe_once:
        assert client is not None
        client.subscribe(args.destination)
        frame = client.recv_message(timeout=args.probe_timeout)
        print(frame["body"])
        client.close()
        print("probe received one message", file=sys.stderr)
        return 0

    start = time.perf_counter()
    sent = 0

    try:
        while True:
            if args.count > 0 and sent >= args.count:
                break
            if args.duration > 0 and (time.perf_counter() - start) >= args.duration:
                break

            pace(start, sent, args.rate)
            sequence = sent + 1
            alert = build_alert(sequence, rng)
            payload = json.dumps(alert, ensure_ascii=False, separators=(",", ":"))

            if args.dry_run:
                print(payload)
            else:
                assert client is not None
                client.send_json(args.destination, payload)

            sent += 1
            if args.progress_every > 0 and sent % args.progress_every == 0:
                elapsed = max(time.perf_counter() - start, 1e-9)
                print(f"sent={sent} avg_rate={sent / elapsed:.1f}/s", file=sys.stderr)
    except KeyboardInterrupt:
        print("Interrupted by user", file=sys.stderr)
    finally:
        if client is not None:
            client.close()

    elapsed = max(time.perf_counter() - start, 1e-9)
    print(f"done sent={sent} elapsed={elapsed:.2f}s avg_rate={sent / elapsed:.1f}/s", file=sys.stderr)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
