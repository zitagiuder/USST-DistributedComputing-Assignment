const { createId } = require('../utils/ids');
const { normalizeEventType, normalizeSeverity } = require('./riskEngine');

function toText(value, fallback = '') {
  if (value === null || value === undefined) {
    return fallback;
  }
  return String(value).trim();
}

function normalizeTimestamp(value) {
  if (!value) {
    return new Date().toISOString();
  }

  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return new Date().toISOString();
  }

  return date.toISOString();
}

function parseJsonPayload(text, label) {
  try {
    return JSON.parse(text);
  } catch (error) {
    throw new Error(`Invalid ${label} JSON: ${error.message}`);
  }
}

function normalizeSensorEvent(input) {
  const source = input && typeof input === 'object' ? input : {};
  const sensorId = toText(source.sensorId);
  const location = toText(source.location);
  const eventType = normalizeEventType(source.eventType || source.type);
  const sensorType = toText(source.sensorType || source.deviceType || source.category || 'unknown_sensor');
  const detail = toText(source.detail || source.message || source.description || '');
  const severityHint = normalizeSeverity(source.severityHint || source.severity || source.level);
  const reportedAt = normalizeTimestamp(source.reportedAt || source.timestamp);
  const missing = [];

  if (!sensorId) {
    missing.push('sensorId');
  }
  if (!location) {
    missing.push('location');
  }
  if (!eventType || eventType === 'unknown') {
    missing.push('eventType');
  }

  if (missing.length > 0) {
    throw new Error(`Sensor event missing required field(s): ${missing.join(', ')}`);
  }

  return {
    id: source.id ? String(source.id) : createId('evt'),
    sensorId,
    sensorType,
    location,
    eventType,
    severityHint,
    detail,
    reportedAt,
  };
}

module.exports = {
  normalizeSensorEvent,
  parseJsonPayload,
};

