from __future__ import annotations

import json
import re
from datetime import datetime, timezone
from uuid import uuid4

SEVERITY_ORDER = {
    "low": 0,
    "medium": 1,
    "high": 2,
    "critical": 3,
}

EVENT_ALIASES = {
    "waterlogging": "flood",
    "water_log": "flood",
    "flood": "flood",
    "姘存饭": "flood",
    "smoke": "smoke",
    "鐑熼浘": "smoke",
    "fire": "fire",
    "鐏伨": "fire",
    "power_overload": "power_overload",
    "overload": "power_overload",
    "鐢佃矾杩囪浇": "power_overload",
    "extreme_weather": "extreme_weather",
    "extremeweather": "extreme_weather",
    "鏋佺澶╂皵": "extreme_weather",
    "intrusion": "intrusion",
    "闂叆": "intrusion",
    "鍏ヤ镜": "intrusion",
}

SEVERITY_ALIASES = {
    "low": "low",
    "浣�": "low",
    "medium": "medium",
    "mid": "medium",
    "涓�": "medium",
    "涓瓑": "medium",
    "high": "high",
    "楂�": "high",
    "critical": "critical",
    "urgent": "critical",
    "涓ラ噸": "critical",
    "绱ф€�": "critical",
}

RULES = {
    "flood": {
        "severity": "critical",
        "title": "积水/水浸告警",
        "summary": "在 {location} 检测到积水或水浸风险，需要立即封控现场。",
        "actions": {
            "security": "保卫处立即封锁 {location}，控制闸机并疏散人员。",
            "medical": "医务室派出急救力量，检查是否有被困或受伤人员。",
            "communications": "通知中心发送全校短信并启动广播提醒。",
        },
    },
    "smoke": {
        "severity": "critical",
        "title": "烟雾告警",
        "summary": "在 {location} 检测到烟雾，需尽快排查是否存在火情。",
        "actions": {
            "security": "保卫处赶往 {location}，组织疏散并封控出入口。",
            "medical": "医务室进入应急待命状态。",
            "communications": "通知中心发送火情提醒并广播疏散信息。",
        },
    },
    "fire": {
        "severity": "critical",
        "title": "火灾告警",
        "summary": "在 {location} 检测到火灾风险，需要立即启动应急预案。",
        "actions": {
            "security": "保卫处立即联动消防和校内疏散。",
            "medical": "医务室派出急救力量并准备伤员接收。",
            "communications": "通知中心发送全校短信并接管广播。",
        },
    },
    "power_overload": {
        "severity": "high",
        "title": "电路过载告警",
        "summary": "在 {location} 检测到电路过载，需要优先断电和巡检。",
        "actions": {
            "security": "保卫处到场确认并配合断电。",
            "communications": "通知中心发布停电或检修提醒。",
        },
    },
    "extreme_weather": {
        "severity": "high",
        "title": "极端天气预警",
        "summary": "外部极端天气可能影响 {location} 的正常运行，需要提前通知。",
        "actions": {
            "security": "保卫处加强重点区域巡查并控制人流。",
            "communications": "通知中心发布天气预警和分流信息。",
        },
    },
    "intrusion": {
        "severity": "medium",
        "title": "异常闯入告警",
        "summary": "在 {location} 发现疑似异常闯入，需要立即核查。",
        "actions": {
            "security": "保卫处立即核查 {location}，确认是否为误报。",
        },
    },
    "default": {
        "severity": "low",
        "title": "一般告警",
        "summary": "监测到一般异常，请持续观察。",
        "actions": {
            "security": "保卫处巡查现场，确认是否需要升级处置。",
            "communications": "通知中心记录事件并保持信息通道。",
        },
    },
}


def create_id(prefix: str) -> str:
    return f"{prefix}_{uuid4().hex[:12]}"


def now_iso() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")


def normalize_token(value: object) -> str:
    text = str(value or "").strip().lower()
    text = re.sub(r"[\s-]+", "_", text)
    text = re.sub(r"[^\w\u4e00-\u9fff_]+", "", text)
    return text


def normalize_event_type(value: object) -> str:
    raw = str(value or "").strip()
    if not raw:
        return "unknown"
    token = normalize_token(raw)
    return EVENT_ALIASES.get(raw) or EVENT_ALIASES.get(token) or token or "unknown"


def normalize_severity(value: object) -> str | None:
    raw = str(value or "").strip()
    if not raw:
        return None
    token = normalize_token(raw)
    return SEVERITY_ALIASES.get(raw) or SEVERITY_ALIASES.get(token)


def normalize_timestamp(value: object) -> str:
    if not value:
        return now_iso()
    try:
        parsed = datetime.fromisoformat(str(value).replace("Z", "+00:00"))
    except ValueError:
        return now_iso()
    return parsed.astimezone(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")


def parse_json_payload(text: str, label: str) -> dict:
    try:
        return json.loads(text)
    except Exception as exc:  # noqa: BLE001
        raise ValueError(f"Invalid {label} JSON: {exc}") from exc


def highest_severity(a: str | None, b: str | None) -> str | None:
    if not a:
        return b
    if not b:
        return a
    return a if SEVERITY_ORDER.get(a, -1) >= SEVERITY_ORDER.get(b, -1) else b


def departments_for_severity(severity: str | None) -> list[str]:
    if severity == "critical":
        return ["security", "medical", "communications"]
    if severity == "high":
        return ["security", "communications"]
    if severity == "medium":
        return ["security"]
    return []


def fill_template(template: str, values: dict) -> str:
    return re.sub(r"\{(\w+)\}", lambda match: str(values.get(match.group(1), "")), template)


def build_actions(rule: dict, target_departments: list[str], event: dict) -> dict:
    actions: dict[str, str] = {}
    fallback = RULES["default"]["actions"]
    for department in target_departments:
        template = rule["actions"].get(department) or fallback.get(department) or f"{department} 执行对应预案。"
        actions[department] = fill_template(template, event)
    return actions


def evaluate_sensor_event(event: dict) -> dict:
    event_type = normalize_event_type(event.get("eventType") or event.get("type") or event.get("sensorType"))
    rule = RULES.get(event_type) or RULES["default"]
    hint_severity = normalize_severity(event.get("severityHint") or event.get("severity") or event.get("level"))
    severity = highest_severity(rule["severity"], hint_severity)
    target_departments = departments_for_severity(severity)
    summary = fill_template(rule["summary"], event)
    actions = build_actions(rule, target_departments, event)

    return {
        "ruleKey": event_type if event_type in RULES else "default",
        "eventType": event_type,
        "severity": severity,
        "title": rule["title"],
        "summary": summary,
        "targetDepartments": target_departments,
        "actions": actions,
        "shouldBroadcast": severity != "low",
    }


def build_emergency_notice(event: dict, decision: dict) -> dict:
    return {
        "id": create_id("cmd"),
        "type": "emergency_notice",
        "sourceEventId": event["id"],
        "sensorId": event["sensorId"],
        "sensorType": event["sensorType"],
        "location": event["location"],
        "eventType": decision["eventType"],
        "severity": decision["severity"],
        "title": decision["title"],
        "summary": decision["summary"],
        "targetDepartments": decision["targetDepartments"],
        "actions": decision["actions"],
        "createdAt": now_iso(),
    }


def normalize_sensor_event(input_data: dict | None) -> dict:
    source = input_data if isinstance(input_data, dict) else {}
    sensor_id = str(source.get("sensorId") or "").strip()
    location = str(source.get("location") or "").strip()
    event_type = normalize_event_type(source.get("eventType") or source.get("type"))
    sensor_type = str(source.get("sensorType") or source.get("deviceType") or source.get("category") or "unknown_sensor").strip()
    detail = str(source.get("detail") or source.get("message") or source.get("description") or "").strip()
    severity_hint = normalize_severity(source.get("severityHint") or source.get("severity") or source.get("level"))
    reported_at = normalize_timestamp(source.get("reportedAt") or source.get("timestamp"))
    missing: list[str] = []

    if not sensor_id:
        missing.append("sensorId")
    if not location:
        missing.append("location")
    if not event_type or event_type == "unknown":
        missing.append("eventType")
    if missing:
        raise ValueError(f"Sensor event missing required field(s): {', '.join(missing)}")

    return {
        "id": str(source.get("id") or create_id("evt")),
        "sensorId": sensor_id,
        "sensorType": sensor_type,
        "location": location,
        "eventType": event_type,
        "severityHint": severity_hint,
        "detail": detail,
        "reportedAt": reported_at,
    }


def build_demo_events(name: str) -> list[dict]:
    if name == "fire":
        return [
            {
                "sensorId": "FIRE-01",
                "sensorType": "smoke_detector",
                "location": "实验楼三层",
                "eventType": "fire",
                "detail": "烟感与温升同时异常",
            }
        ]
    if name == "weather":
        return [
            {
                "sensorId": "WEA-01",
                "sensorType": "weather_station",
                "location": "南门广场",
                "eventType": "extreme_weather",
                "detail": "大风红色预警",
            }
        ]
    if name == "power":
        return [
            {
                "sensorId": "PWR-01",
                "sensorType": "power_meter",
                "location": "图书馆配电室",
                "eventType": "power_overload",
                "detail": "负载持续高位",
            }
        ]
    if name == "intrusion":
        return [
            {
                "sensorId": "SEC-01",
                "sensorType": "camera_ai",
                "location": "北门围栏",
                "eventType": "intrusion",
                "detail": "检测到异常闯入",
            }
        ]
    return [
        {
            "sensorId": "FLOOD-01",
            "sensorType": "water_level",
            "location": "北校区地下车库",
            "eventType": "flood",
            "detail": "水位快速上升",
        },
        {
            "sensorId": "FIRE-02",
            "sensorType": "smoke_detector",
            "location": "综合楼二层",
            "eventType": "smoke",
            "detail": "烟雾浓度快速增加",
        },
        {
            "sensorId": "PWR-03",
            "sensorType": "power_meter",
            "location": "体育馆配电室",
            "eventType": "power_overload",
            "detail": "用电负载接近上限",
        },
    ]

