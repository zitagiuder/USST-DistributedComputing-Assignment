from __future__ import annotations

import os
from dataclasses import dataclass, field


def env_int(name: str, fallback: int) -> int:
    raw = os.getenv(name)
    if raw is None or raw == "":
        return fallback
    try:
        return int(raw)
    except ValueError:
        return fallback


@dataclass(frozen=True)
class BrokerConfig:
    mode: str = "auto"
    host: str = "127.0.0.1"
    port: int = 61613
    login: str = "admin"
    passcode: str = "admin"
    virtual_host: str = "localhost"
    connect_timeout_ms: int = 3000
    fallback_to_memory: bool = True
    queue_prefetch_size: int = 1


@dataclass(frozen=True)
class AppConfig:
    app_name: str = "campus-warning-system-fastapi"
    http_port: int = 3001
    processor_id: str = "warning-b"
    broker: BrokerConfig = field(default_factory=BrokerConfig)


def load_config() -> AppConfig:
    return AppConfig(
        app_name="campus-warning-system-fastapi",
        http_port=env_int("HTTP_PORT", 3001),
        processor_id=os.getenv("WARNING_PROCESSOR_ID") or os.getenv("PROCESSOR_ID") or f"warning-b-{os.getpid()}",
        broker=BrokerConfig(
            mode=str(os.getenv("BROKER_MODE", "auto")).lower(),
            host=os.getenv("BROKER_HOST", "127.0.0.1"),
            port=env_int("BROKER_PORT", 61613),
            login=os.getenv("BROKER_LOGIN", "admin"),
            passcode=os.getenv("BROKER_PASSCODE", "admin"),
            virtual_host=os.getenv("BROKER_VHOST", "localhost"),
            connect_timeout_ms=env_int("BROKER_CONNECT_TIMEOUT_MS", 3000),
            fallback_to_memory=os.getenv("BROKER_FALLBACK", "1") != "0",
            queue_prefetch_size=env_int("BROKER_QUEUE_PREFETCH", 1),
        ),
    )
