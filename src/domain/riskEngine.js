const { createId } = require('../utils/ids');

const SEVERITY_ORDER = {
  low: 0,
  medium: 1,
  high: 2,
  critical: 3,
};

const EVENT_ALIASES = new Map([
  ['waterlogging', 'flood'],
  ['water_log', 'flood'],
  ['flood', 'flood'],
  ['积水', 'flood'],
  ['水淹', 'flood'],
  ['smoke', 'smoke'],
  ['烟雾', 'smoke'],
  ['fire', 'fire'],
  ['火灾', 'fire'],
  ['power_overload', 'power_overload'],
  ['overload', 'power_overload'],
  ['电路过载', 'power_overload'],
  ['extreme_weather', 'extreme_weather'],
  ['extremeweather', 'extreme_weather'],
  ['极端天气', 'extreme_weather'],
  ['intrusion', 'intrusion'],
  ['闯入', 'intrusion'],
  ['入侵', 'intrusion'],
]);

const SEVERITY_ALIASES = new Map([
  ['low', 'low'],
  ['低', 'low'],
  ['medium', 'medium'],
  ['mid', 'medium'],
  ['中', 'medium'],
  ['中等', 'medium'],
  ['high', 'high'],
  ['高', 'high'],
  ['critical', 'critical'],
  ['urgent', 'critical'],
  ['严重', 'critical'],
  ['紧急', 'critical'],
]);

const RULES = {
  flood: {
    severity: 'critical',
    title: '积水/水淹告警',
    summary: '在 {location} 检测到积水或水淹风险，需要立即封控现场。',
    actions: {
      security: '保卫处立即封闭 {location}，控制闸机并疏散人员。',
      medical: '医务室派出急救力量，检查是否有被困或受伤人员。',
      communications: '通知中心发送全校短信并启动广播提醒。',
    },
  },
  smoke: {
    severity: 'critical',
    title: '烟雾告警',
    summary: '在 {location} 检测到烟雾，需要立即排查是否存在火灾。',
    actions: {
      security: '保卫处赶赴 {location}，组织疏散并封控出入口。',
      medical: '医务室进入急救待命状态。',
      communications: '通知中心发送火情提醒并广播疏散信息。',
    },
  },
  fire: {
    severity: 'critical',
    title: '火灾告警',
    summary: '在 {location} 检测到火灾风险，需要立即启动应急预案。',
    actions: {
      security: '保卫处立即联动消防和校内疏散。',
      medical: '医务室派出急救力量并准备伤员接收。',
      communications: '通知中心发送全校短信并接管广播。',
    },
  },
  power_overload: {
    severity: 'high',
    title: '电路过载告警',
    summary: '在 {location} 检测到电路过载，需要优先断电和巡检。',
    actions: {
      security: '保卫处到场确认并配合断电。',
      communications: '通知中心发布停电或检修提醒。',
    },
  },
  extreme_weather: {
    severity: 'high',
    title: '极端天气预警',
    summary: '外部极端天气可能影响 {location} 的正常运行，需要提前通知。',
    actions: {
      security: '保卫处加强重点区域巡查并控制人流。',
      communications: '通知中心发布天气预警和停课/分流信息。',
    },
  },
  intrusion: {
    severity: 'medium',
    title: '异常闯入告警',
    summary: '在 {location} 发现疑似异常闯入，需要立即核查。',
    actions: {
      security: '保卫处立即核查 {location}，确认是否为误报。',
    },
  },
  default: {
    severity: 'low',
    title: '一般告警',
    summary: '监测到一般异常，请持续观察。',
    actions: {
      security: '保卫处巡查现场，确认是否需要升级处置。',
      communications: '通知中心记录事件并保持信息通道。',
    },
  },
};

function normalizeToken(value) {
  return String(value ?? '')
    .trim()
    .toLowerCase()
    .replace(/[\s-]+/g, '_')
    .replace(/[^\w\u4e00-\u9fff_]+/g, '');
}

function normalizeEventType(value) {
  const raw = String(value ?? '').trim();
  if (!raw) {
    return 'unknown';
  }

  return EVENT_ALIASES.get(raw) || EVENT_ALIASES.get(normalizeToken(raw)) || normalizeToken(raw) || 'unknown';
}

function normalizeSeverity(value) {
  const raw = String(value ?? '').trim();
  if (!raw) {
    return undefined;
  }

  return SEVERITY_ALIASES.get(raw) || SEVERITY_ALIASES.get(normalizeToken(raw));
}

function compareSeverity(a, b) {
  return (SEVERITY_ORDER[a] ?? -1) - (SEVERITY_ORDER[b] ?? -1);
}

function highestSeverity(a, b) {
  if (!a) return b;
  if (!b) return a;
  return compareSeverity(a, b) >= 0 ? a : b;
}

function departmentsForSeverity(severity) {
  switch (severity) {
    case 'critical':
      return ['security', 'medical', 'communications'];
    case 'high':
      return ['security', 'communications'];
    case 'medium':
      return ['security'];
    default:
      return [];
  }
}

function fillTemplate(template, values) {
  return template.replace(/\{(\w+)\}/g, (_, key) => String(values[key] ?? ''));
}

function buildActions(rule, targetDepartments, event) {
  const actions = {};
  const fallback = RULES.default.actions;

  for (const dept of targetDepartments) {
    const template = rule.actions[dept] || fallback[dept] || `${dept} 执行对应预案。`;
    actions[dept] = fillTemplate(template, event);
  }

  return actions;
}

function evaluateSensorEvent(event) {
  const eventType = normalizeEventType(event.eventType || event.type || event.sensorType);
  const rule = RULES[eventType] || RULES.default;
  const hintSeverity = normalizeSeverity(event.severityHint || event.severity || event.level);
  const severity = highestSeverity(rule.severity, hintSeverity);
  const targetDepartments = departmentsForSeverity(severity);
  const summary = fillTemplate(rule.summary, event);
  const actions = buildActions(rule, targetDepartments, event);

  return {
    ruleKey: RULES[eventType] ? eventType : 'default',
    eventType,
    severity,
    title: rule.title,
    summary,
    targetDepartments,
    actions,
    shouldBroadcast: severity !== 'low',
  };
}

function buildEmergencyNotice(event, decision) {
  return {
    id: createId('cmd'),
    type: 'emergency_notice',
    sourceEventId: event.id,
    sensorId: event.sensorId,
    sensorType: event.sensorType,
    location: event.location,
    eventType: decision.eventType,
    severity: decision.severity,
    title: decision.title,
    summary: decision.summary,
    targetDepartments: decision.targetDepartments,
    actions: decision.actions,
    createdAt: new Date().toISOString(),
  };
}

module.exports = {
  SEVERITY_ORDER,
  normalizeEventType,
  normalizeSeverity,
  evaluateSensorEvent,
  buildEmergencyNotice,
};

