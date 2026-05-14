const state = {
  snapshot: null,
  autoRefresh: true,
  timer: null,
  intervalMs: 4000,
  filters: {
    query: '',
    severity: 'all',
  },
  selected: null,
  collections: {
    events: [],
    decisions: [],
    actions: [],
    topicActions: [],
    brokerMessages: [],
  },
};

const elements = {
  brokerPill: document.getElementById('broker-pill'),
  lastUpdated: document.getElementById('last-updated'),
  processorInfo: document.getElementById('processor-info'),
  queueInfo: document.getElementById('queue-info'),
  topicInfo: document.getElementById('topic-info'),
  metrics: document.getElementById('metrics'),
  eventsBody: document.getElementById('events-body'),
  decisionsBody: document.getElementById('decisions-body'),
  actionsBody: document.getElementById('actions-body'),
  topicActionsBody: document.getElementById('topic-actions-body'),
  brokerBody: document.getElementById('broker-body'),
  responseBox: document.getElementById('response-box'),
  refreshBtn: document.getElementById('refresh-btn'),
  eventForm: document.getElementById('event-form'),
  autoToggle: document.getElementById('auto-toggle'),
  intervalInput: document.getElementById('refresh-interval'),
  searchInput: document.getElementById('search-input'),
  severityFilter: document.getElementById('severity-filter'),
  detailTitle: document.getElementById('detail-title'),
  detailBadge: document.getElementById('detail-badge'),
  detailMeta: document.getElementById('detail-meta'),
  detailSummary: document.getElementById('detail-summary'),
  detailBody: document.getElementById('detail-body'),
};

function escapeHtml(value) {
  return String(value ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function formatTime(value) {
  if (!value) return '-';
  return new Date(value).toLocaleString('zh-CN', { hour12: false });
}

function tagClass(value) {
  const text = String(value || '').toLowerCase();
  if (['critical', 'failed', 'error'].includes(text)) return 'bad';
  if (['high', 'warning', 'warn'].includes(text)) return 'warn';
  if (['sent', 'received', 'done', 'memory', 'stomp', 'accepted', 'ok', 'running'].includes(text)) return 'good';
  return 'neutral';
}

function recordSeverity(record, kind) {
  if (!record) return 'unknown';
  if (kind === 'events') return record.previewSeverity || record.severityHint || record.severity || 'unknown';
  if (kind === 'decisions') return record.severity || 'unknown';
  if (kind === 'actions') return record.severity || 'unknown';
  return record.severity || record.status || 'unknown';
}

function rowText(record) {
  return JSON.stringify(record).toLowerCase();
}

function recordKey(kind, record) {
  if (!record) return `${kind}:unknown`;
  return `${kind}:${record.id || record.refId || record.commandId || record.destination || record.sensorId || record.at || record.acceptedAt || record.reportedAt}`;
}

function matchesFilters(record, kind) {
  const query = state.filters.query.trim().toLowerCase();
  const severity = state.filters.severity;
  if (query && !rowText(record).includes(query)) {
    return false;
  }
  if (severity !== 'all') {
    const actual = String(recordSeverity(record, kind)).toLowerCase();
    if (actual !== severity) {
      return false;
    }
  }
  return true;
}

function setResponse(payload) {
  elements.responseBox.textContent = JSON.stringify(payload, null, 2);
}

function detailLabel(kind) {
  switch (kind) {
    case 'events':
      return '传感器事件';
    case 'decisions':
      return '预警决策';
    case 'actions':
      return '部门处置';
    case 'topicActions':
      return 'Topic广播动作';
    case 'broker':
      return '总线记录';
    default:
      return '系统状态';
  }
}

function selectRecord(kind, record) {
  state.selected = {
    kind,
    key: recordKey(kind, record),
    record,
  };
  renderDetail();
}

function renderDetail() {
  const selected = state.selected;
  if (!selected) {
    elements.detailTitle.textContent = '未选择记录';
    elements.detailBadge.className = 'status-pill neutral';
    elements.detailBadge.textContent = '等待点击';
    elements.detailMeta.textContent = '点击任意表格行查看完整上下文。';
    elements.detailSummary.textContent = '当前没有选中的记录。';
    elements.detailBody.textContent = '选择一条事件、决策、处置或 broker 记录后，这里会显示详情。';
    return;
  }

  const { kind, record } = selected;
  const severity = recordSeverity(record, kind);
  elements.detailTitle.textContent = detailLabel(kind);
  elements.detailBadge.className = `status-pill ${tagClass(severity)}`;
  elements.detailBadge.textContent = String(severity || 'unknown');
  const pieces = [];
  if (record.id) pieces.push(`id: ${record.id}`);
  if (record.refId) pieces.push(`refId: ${record.refId}`);
  if (record.sensorId) pieces.push(`sensorId: ${record.sensorId}`);
  if (record.processorId || record.submittedByProcessorId) {
    pieces.push(`processor: ${record.processorId || record.submittedByProcessorId}`);
  }
  if (record.destination) pieces.push(`destination: ${record.destination}`);
  if (record.department) pieces.push(`department: ${record.department}`);
  if (record.at || record.acceptedAt || record.reportedAt) {
    pieces.push(`time: ${formatTime(record.at || record.acceptedAt || record.reportedAt)}`);
  }
  elements.detailMeta.textContent = pieces.length > 0 ? pieces.join(' | ') : '无额外元数据';
  elements.detailSummary.textContent =
    record.summary || record.title || record.detail || record.action || record.commandId || '该记录没有独立摘要字段。';
  elements.detailBody.textContent = JSON.stringify(record, null, 2);
}

function renderMetrics(snapshot) {
  const { status = {} } = snapshot || {};
  const counts = status.counts || {};
  const cards = [
    ['告警事件', counts.sensorEvents ?? 0, '消息入口: 传感器上报'],
    ['预警决策', counts.warningDecisions ?? 0, '判断结果: 通常 1 事件生成 1 决策'],
    ['处置动作', counts.departmentActions ?? 0, '执行结果: 1 决策可触发多个部门'],
    ['Topic动作', counts.topicActions ?? 0, '广播结果: 1 消息触发多个订阅者'],
    ['总线消息', counts.brokerMessages ?? 0, 'MQ 痕迹: 队列和主题收发记录'],
  ];

  elements.metrics.innerHTML = cards
    .map(
      ([label, value, note]) => `
        <article class="metric card">
          <div class="label">${escapeHtml(label)}</div>
          <div class="value">${escapeHtml(value)}</div>
          <div class="note">${escapeHtml(note)}</div>
        </article>
      `
    )
    .join('');

  elements.brokerPill.textContent = `${status.brokerMode || 'unknown'} broker`;
  elements.brokerPill.className = `status-pill ${tagClass(status.brokerMode)}`;
  elements.processorInfo.textContent = `处理程序: ${status.processorId || '-'}`;
  elements.queueInfo.textContent = `队列: ${status.queueDestination || '-'}`;
  elements.topicInfo.textContent = `主题: ${status.topicDestination || '-'}`;
  elements.lastUpdated.textContent = `最后刷新: ${new Date().toLocaleTimeString('zh-CN', { hour12: false })}`;
}

function renderRows(tbody, rows) {
  tbody.innerHTML = rows.join('');
}

function renderTables(snapshot) {
  const store = snapshot?.store || {};
  const allEvents = store.sensorEvents || [];
  const allDecisions = store.warningDecisions || [];
  const allActions = store.departmentActions || [];
  const allTopicActions = store.topicActions || [];
  const allBrokerMessages = store.brokerMessages || [];

  const events = allEvents.filter((item) => matchesFilters(item, 'events')).slice(-8).reverse();
  const decisions = allDecisions.filter((item) => matchesFilters(item, 'decisions')).slice(-8).reverse();
  const actions = allActions.filter((item) => matchesFilters(item, 'actions')).slice(-8).reverse();
  const topicActions = allTopicActions.filter((item) => matchesFilters(item, 'topicActions')).slice(-8).reverse();
  const brokerMessages = allBrokerMessages.filter((item) => matchesFilters(item, 'broker')).slice(-10).reverse();

  state.collections = {
    events,
    decisions,
    actions,
    topicActions,
    brokerMessages,
  };

  renderRows(
    elements.eventsBody,
    events.map(
      (item, index) => `
        <tr class="row-clickable" data-kind="events" data-index="${index}">
          <td>${escapeHtml(formatTime(item.acceptedAt || item.reportedAt))}</td>
          <td>${escapeHtml(item.sensorId || '-')}</td>
          <td>${escapeHtml(item.eventType || '-')}</td>
          <td>${escapeHtml(item.location || '-')}</td>
          <td><span class="tag ${tagClass(recordSeverity(item, 'events'))}">${escapeHtml(recordSeverity(item, 'events'))}</span></td>
        </tr>
      `
    )
  );

  renderRows(
    elements.decisionsBody,
    decisions.map(
      (item, index) => `
        <tr class="row-clickable" data-kind="decisions" data-index="${index}">
          <td>${escapeHtml(item.title || '-')}</td>
          <td><span class="tag ${tagClass(item.severity)}">${escapeHtml(item.severity || '-')}</span></td>
          <td>${escapeHtml(Array.isArray(item.targetDepartments) ? item.targetDepartments.join(', ') : '-')}</td>
          <td><span class="tag ${item.broadcasted ? 'good' : 'neutral'}">${item.broadcasted ? 'yes' : 'no'}</span></td>
        </tr>
      `
    )
  );

  renderRows(
    elements.actionsBody,
    actions.map(
      (item, index) => `
        <tr class="row-clickable" data-kind="actions" data-index="${index}">
          <td>${escapeHtml(item.departmentLabel || item.department || '-')}</td>
          <td>${escapeHtml(item.commandId || '-')}</td>
          <td>${escapeHtml(typeof item.durationMs === 'number' ? `${item.durationMs} ms` : '-')}</td>
          <td><span class="tag ${tagClass(item.status)}">${escapeHtml(item.status || '-')}</span></td>
        </tr>
      `
    )
  );

  renderRows(
    elements.topicActionsBody,
    topicActions.map(
      (item, index) => `
        <tr class="row-clickable" data-kind="topicActions" data-index="${index}">
          <td>${escapeHtml(formatTime(item.startedAt || item.at))}</td>
          <td>${escapeHtml(item.subscriberLabel || item.subscriber || '-')}</td>
          <td>${escapeHtml(item.sourceEventId || '-')}</td>
          <td>${escapeHtml(item.location || '-')}</td>
          <td>${escapeHtml(item.action || '-')}</td>
          <td><span class="tag ${tagClass(item.status)}">${escapeHtml(item.status || '-')}</span></td>
        </tr>
      `
    )
  );

  renderRows(
    elements.brokerBody,
    brokerMessages.map(
      (item, index) => `
        <tr class="row-clickable" data-kind="broker" data-index="${index}">
          <td>${escapeHtml(item.direction || '-')}</td>
          <td>${escapeHtml(item.destination || '-')}</td>
          <td>${escapeHtml(item.messageType || '-')}</td>
          <td>${escapeHtml(item.refId || '-')}</td>
          <td><span class="tag ${tagClass(item.status)}">${escapeHtml(item.status || '-')}</span></td>
          <td>${escapeHtml(item.processorId || '-')}</td>
          <td>${escapeHtml(formatTime(item.at))}</td>
        </tr>
      `
    )
  );

  if (!state.selected && events.length > 0) {
    selectRecord('events', events[0]);
  } else if (state.selected) {
    const collection = state.collections[state.selected.kind] || [];
    const next = collection.find((item) => recordKey(state.selected.kind, item) === state.selected.key);
    if (next) {
      state.selected = {
        ...state.selected,
        record: next,
      };
      renderDetail();
    } else if (collection[0]) {
      selectRecord(state.selected.kind, collection[0]);
    } else {
      renderDetail();
    }
  } else {
    renderDetail();
  }
}

function render(snapshot) {
  state.snapshot = snapshot;
  renderMetrics(snapshot);
  renderTables(snapshot);
}

async function requestJson(path, options) {
  const response = await fetch(path, {
    headers: { 'content-type': 'application/json' },
    ...options,
  });

  const text = await response.text();
  let payload = null;
  if (text) {
    try {
      payload = JSON.parse(text);
    } catch (error) {
      payload = { raw: text };
    }
  }

  if (!response.ok) {
    const message = payload?.error || response.statusText || 'Request failed';
    throw new Error(message);
  }

  return payload;
}

async function refresh() {
  const snapshot = await requestJson('/api/snapshot');
  render(snapshot);
  setResponse({
    ok: true,
    timestamp: new Date().toISOString(),
    processorId: snapshot.status?.processorId,
    counts: snapshot.store
      ? {
          sensorEvents: snapshot.store.sensorEvents.length,
          warningDecisions: snapshot.store.warningDecisions.length,
          departmentActions: snapshot.store.departmentActions.length,
          topicActions: snapshot.store.topicActions?.length || 0,
          brokerMessages: snapshot.store.brokerMessages.length,
        }
      : {},
  });
}

async function submitEvent(payload) {
  const result = await requestJson('/api/sensors/report', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

  setResponse(result);
  await refresh();
}

async function submitTopicDemo(payload) {
  const result = await requestJson('/api/topic-demo/report', {
    method: 'POST',
    body: JSON.stringify(payload),
  });

  setResponse(result);
  setTimeout(() => refresh().catch(showError), 600);
}

async function submitForm(event) {
  event.preventDefault();
  const form = new FormData(elements.eventForm);
  const payload = Object.fromEntries(form.entries());
  if (!payload.severityHint) {
    delete payload.severityHint;
  }
  await submitEvent(payload);
}

function presetEvent(kind) {
  switch (kind) {
    case 'fire':
      return {
        sensorId: 'FIRE-01',
        sensorType: 'smoke_detector',
        location: '实验楼三层',
        eventType: 'fire',
        severityHint: 'critical',
        detail: '烟感和温升同时异常',
      };
    case 'weather':
      return {
        sensorId: 'WEA-01',
        sensorType: 'weather_station',
        location: '南门广场',
        eventType: 'extreme_weather',
        severityHint: 'high',
        detail: '强风和强降雨预警',
      };
    case 'power':
      return {
        sensorId: 'PWR-01',
        sensorType: 'power_meter',
        location: '图书馆配电室',
        eventType: 'power_overload',
        severityHint: 'high',
        detail: '负载持续偏高',
      };
    case 'intrusion':
      return {
        sensorId: 'SEC-01',
        sensorType: 'camera_ai',
        location: '北门围栏',
        eventType: 'intrusion',
        severityHint: 'medium',
        detail: '检测到异常闯入',
      };
    case 'flood':
    default:
      return {
        sensorId: 'FLOOD-01',
        sensorType: 'water_level',
        location: '北校区地下车库',
        eventType: 'flood',
        severityHint: 'critical',
        detail: '水位快速上升，可能影响设备和通行',
      };
  }
}

async function submitPreset(kind) {
  await submitEvent(presetEvent(kind));
}

async function seedScenario(name) {
  const result = await requestJson('/api/demo/seed', {
    method: 'POST',
    body: JSON.stringify({ scenario: name }),
  });

  setResponse(result);
  await refresh();
}

function syncAutoToggle() {
  elements.autoToggle.textContent = state.autoRefresh ? '开启' : '暂停';
  elements.autoToggle.className = state.autoRefresh ? 'primary' : 'ghost';
}

function updateTimer() {
  if (state.timer) {
    clearInterval(state.timer);
  }
  state.timer = setInterval(() => {
    if (state.autoRefresh) {
      refresh().catch(showError);
    }
  }, state.intervalMs);
}

function bindEvents() {
  elements.refreshBtn.addEventListener('click', () => refresh().catch(showError));
  elements.eventForm.addEventListener('submit', (event) => {
    submitForm(event).catch(showError);
  });

  document.querySelectorAll('[data-scenario]').forEach((button) => {
    button.addEventListener('click', () => {
      seedScenario(button.dataset.scenario).catch(showError);
    });
  });

  document.querySelectorAll('[data-preset]').forEach((button) => {
    button.addEventListener('click', () => {
      submitPreset(button.dataset.preset).catch(showError);
    });
  });

  document.querySelectorAll('[data-topic-demo]').forEach((button) => {
    button.addEventListener('click', () => {
      submitTopicDemo(presetEvent(button.dataset.topicDemo)).catch(showError);
    });
  });

  document.querySelectorAll('tbody').forEach((tbody) => {
    tbody.addEventListener('click', (event) => {
      const row = event.target.closest('tr[data-kind][data-index]');
      if (!row) return;
      const kind = row.dataset.kind;
      const index = Number(row.dataset.index);
      const record = state.collections[kind]?.[index];
      if (record) {
        selectRecord(kind, record);
      }
    });
  });

  elements.autoToggle.addEventListener('click', () => {
    state.autoRefresh = !state.autoRefresh;
    syncAutoToggle();
    if (state.autoRefresh) {
      refresh().catch(showError);
    }
  });

  elements.intervalInput.addEventListener('change', () => {
    const next = Number(elements.intervalInput.value);
    if (Number.isFinite(next) && next >= 1000) {
      state.intervalMs = next;
      updateTimer();
    }
  });

  elements.searchInput.addEventListener('input', () => {
    state.filters.query = elements.searchInput.value;
    refresh().catch(showError);
  });

  elements.severityFilter.addEventListener('change', () => {
    state.filters.severity = elements.severityFilter.value;
    refresh().catch(showError);
  });
}

function showError(error) {
  setResponse({
    ok: false,
    error: error.message || String(error),
  });
}

bindEvents();
syncAutoToggle();
updateTimer();
refresh().catch(showError);
