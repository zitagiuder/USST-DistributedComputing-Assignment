from __future__ import annotations

import json
import os
import socket
import subprocess
import sys
import time
import urllib.request
from pathlib import Path


def wait_for_port(host: str, port: int, timeout: float = 20.0) -> None:
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            with socket.create_connection((host, port), timeout=1):
                return
        except OSError:
            time.sleep(0.2)
    raise TimeoutError(f"Timed out waiting for {host}:{port}")


def fetch_json(url: str, data: dict | None = None) -> dict:
    request = urllib.request.Request(url, method="GET")
    if data is not None:
        body = json.dumps(data).encode("utf-8")
        request = urllib.request.Request(url, data=body, method="POST")
        request.add_header("content-type", "application/json")
    with urllib.request.urlopen(request, timeout=20) as response:
        payload = response.read().decode("utf-8")
        return json.loads(payload) if payload else {}


def main() -> int:
    root = Path(__file__).resolve().parent.parent
    python_exe = root / ".venv" / "Scripts" / "python.exe"
    port = 3010
    env = os.environ.copy()
    env["BROKER_MODE"] = "memory"
    env["HTTP_PORT"] = str(port)

    proc = subprocess.Popen(
        [str(python_exe), "-m", "uvicorn", "python_service_b.main:app", "--host", "127.0.0.1", "--port", str(port), "--log-level", "warning"],
        cwd=str(root),
        env=env,
    )

    try:
        wait_for_port("127.0.0.1", port)
        root_html = urllib.request.urlopen(f"http://127.0.0.1:{port}/", timeout=20).read().decode("utf-8")
        assert "校园极端事件预警中心" in root_html

        seed = fetch_json(f"http://127.0.0.1:{port}/api/demo/seed", {"scenario": "mixed"})
        assert seed["scenario"] == "mixed"
        time.sleep(4)

        snapshot = fetch_json(f"http://127.0.0.1:{port}/api/snapshot")
        assert len(snapshot["store"]["sensorEvents"]) == 3
        assert len(snapshot["store"]["warningDecisions"]) == 3
        assert len(snapshot["store"]["departmentActions"]) >= 5

        print("pass - python fastapi smoke test")
        return 0
    finally:
        proc.terminate()
        try:
            proc.wait(timeout=10)
        except subprocess.TimeoutExpired:
            proc.kill()


if __name__ == "__main__":
    raise SystemExit(main())

