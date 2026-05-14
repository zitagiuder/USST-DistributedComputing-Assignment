from __future__ import annotations

import copy


class InMemoryStore:
    def __init__(self, limit: int = 500) -> None:
        self.limit = limit
        self.sensor_events: list[dict] = []
        self.warning_decisions: list[dict] = []
        self.department_actions: list[dict] = []
        self.topic_actions: list[dict] = []
        self.broker_messages: list[dict] = []

    def _push(self, bucket: list[dict], record: dict) -> None:
        bucket.append(copy.deepcopy(record))
        if len(bucket) > self.limit:
            del bucket[0]

    def record_sensor_event(self, record: dict) -> None:
        next_record = copy.deepcopy(record)
        event_id = next_record.get("id")
        if not event_id:
            self._push(self.sensor_events, next_record)
            return

        for index, existing in enumerate(self.sensor_events):
            if existing.get("id") == event_id:
                merged = copy.deepcopy(existing)
                merged.update(next_record)
                self.sensor_events[index] = merged
                return

        self._push(self.sensor_events, next_record)

    def record_warning_decision(self, record: dict) -> None:
        self._push(self.warning_decisions, record)

    def record_department_action(self, record: dict) -> None:
        self._push(self.department_actions, record)

    def record_topic_action(self, record: dict) -> None:
        self._push(self.topic_actions, record)

    def record_broker_message(self, record: dict) -> None:
        self._push(self.broker_messages, record)

    def snapshot(self) -> dict:
        return {
            "sensorEvents": copy.deepcopy(self.sensor_events),
            "warningDecisions": copy.deepcopy(self.warning_decisions),
            "departmentActions": copy.deepcopy(self.department_actions),
            "topicActions": copy.deepcopy(self.topic_actions),
            "brokerMessages": copy.deepcopy(self.broker_messages),
        }

    def counts(self) -> dict:
        return {
            "sensorEvents": len(self.sensor_events),
            "warningDecisions": len(self.warning_decisions),
            "departmentActions": len(self.department_actions),
            "topicActions": len(self.topic_actions),
            "brokerMessages": len(self.broker_messages),
        }
