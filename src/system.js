const { createStore } = require('./domain/store');
const { createBroker } = require('./broker');
const { normalizeSensorEvent, parseJsonPayload } = require('./domain/messages');
const { evaluateSensorEvent, buildEmergencyNotice } = require('./domain/riskEngine');
const { createId } = require('./utils/ids');

const QUEUE_DESTINATION = '/queue/campus.sensor.alerts';
const TOPIC_DESTINATION = '/topic/campus.emergency.actions';

const DEPARTMENTS = [
  { name: 'security', label: '保卫处', delayMs: 240 },
  { name: 'medical', label: '医务室', delayMs: 420 },
  { name: 'communications', label: '通知中心', delayMs: 300 },
];

function wait(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function buildDemoEvents(name) {
  switch (name) {
    case 'fire':
      return [
        {
          sensorId: 'FIRE-01',
          sensorType: 'smoke_detector',
          location: '实验楼三层',
          eventType: 'fire',
          detail: '烟感与温升同时异常',
        },
      ];
    case 'weather':
      return [
        {
          sensorId: 'WEA-01',
          sensorType: 'weather_station',
          location: '南门广场',
          eventType: '极端天气',
          detail: '大风红色预警',
        },
      ];
    case 'power':
      return [
        {
          sensorId: 'PWR-01',
          sensorType: 'power_meter',
          location: '图书馆配电室',
          eventType: 'power_overload',
          detail: '负载持续高位',
        },
      ];
    case 'intrusion':
      return [
        {
          sensorId: 'SEC-01',
          sensorType: 'camera_ai',
          location: '北门围栏',
          eventType: '入侵',
          detail: '检测到异常闯入',
        },
      ];
    case 'mixed':
    default:
      return [
        {
          sensorId: 'FLOOD-01',
          sensorType: 'water_level',
          location: '北校区地下车库',
          eventType: '水淹',
          detail: '水位快速上升',
        },
        {
          sensorId: 'FIRE-02',
          sensorType: 'smoke_detector',
          location: '综合楼二层',
          eventType: 'smoke',
          detail: '烟雾浓度快速增加',
        },
        {
          sensorId: 'PWR-03',
          sensorType: 'power_meter',
          location: '体育馆配电室',
          eventType: 'power_overload',
          detail: '用电负载接近上限',
        },
      ];
  }
}

async function createCampusSystem(config) {
  const store = createStore();
  const brokerInfo = await createBroker(config.broker);
  const broker = brokerInfo.broker;
  const startedAt = new Date().toISOString();
  let pendingJobs = 0;

  if (broker && typeof broker.on === 'function') {
    broker.on('error', (error) => {
      console.error('Broker error:', error.message);
    });
  }

  async function waitForIdle(timeoutMs = 5000) {
    await new Promise((resolve) => setImmediate(resolve));
    const deadline = Date.now() + timeoutMs;

    while (true) {
      if (Date.now() > deadline) {
        throw new Error(`Timed out waiting for ${pendingJobs} pending message job(s)`);
      }
      if (pendingJobs === 0) {
        await new Promise((resolve) => setImmediate(resolve));
        if (pendingJobs === 0) {
          return;
        }
      }
      await wait(25);
    }
  }

  function trackJob(handler) {
    return async (...args) => {
      pendingJobs += 1;
      try {
        return await handler(...args);
      } finally {
        pendingJobs -= 1;
      }
    };
  }

  async function publishDecision(event, decision, receiveAt) {
    const notice = buildEmergencyNotice(event, decision);
    const outbound = {
      direction: 'out',
      destination: TOPIC_DESTINATION,
      messageType: 'emergency_notice',
      refId: notice.id,
      sourceEventId: event.id,
      channel: brokerInfo.mode,
      at: new Date().toISOString(),
      status: 'sent',
    };

    try {
      await broker.send(TOPIC_DESTINATION, JSON.stringify(notice), {
        'content-type': 'application/json',
      });
      decision.broadcasted = true;
      decision.emergencyNoticeId = notice.id;
    } catch (error) {
      outbound.status = 'failed';
      outbound.error = error.message;
      decision.broadcastError = error.message;
      throw error;
    } finally {
      store.recordBrokerMessage(outbound);
      store.recordWarningDecision({
        ...decision,
        receivedAt: receiveAt,
      });
    }
  }

  await broker.subscribe(
    QUEUE_DESTINATION,
    trackJob(async (body) => {
      const receiveAt = new Date().toISOString();
      const event = parseJsonPayload(body, 'sensor event');
      const decisionResult = evaluateSensorEvent(event);
      const decision = {
        id: createId('dec'),
        sourceEventId: event.id,
        sensorId: event.sensorId,
        eventType: decisionResult.eventType,
        severity: decisionResult.severity,
        title: decisionResult.title,
        summary: decisionResult.summary,
        targetDepartments: decisionResult.targetDepartments,
        actions: decisionResult.actions,
        shouldBroadcast: decisionResult.shouldBroadcast,
        broadcasted: false,
        emergencyNoticeId: null,
      };

      store.recordBrokerMessage({
        direction: 'in',
        destination: QUEUE_DESTINATION,
        messageType: 'sensor_event',
        refId: event.id,
        channel: brokerInfo.mode,
        at: receiveAt,
        status: 'received',
      });
      store.recordSensorEvent({
        ...event,
        receivedAt: receiveAt,
        queueDestination: QUEUE_DESTINATION,
        previewSeverity: decisionResult.severity,
        previewDepartments: decisionResult.targetDepartments,
        status: 'received',
      });

      if (decision.shouldBroadcast) {
        await publishDecision(event, decision, receiveAt);
      } else {
        store.recordWarningDecision({
          ...decision,
          receivedAt: receiveAt,
        });
      }
    }),
    { id: 'warning-center', ack: 'auto' }
  );

  for (const department of DEPARTMENTS) {
    await broker.subscribe(
      TOPIC_DESTINATION,
      trackJob(async (body) => {
        const notice = parseJsonPayload(body, 'emergency notice');
        if (!notice.targetDepartments || !notice.targetDepartments.includes(department.name)) {
          return;
        }

        const started = new Date().toISOString();
        store.recordBrokerMessage({
          direction: 'in',
          destination: TOPIC_DESTINATION,
          messageType: 'emergency_notice',
          refId: notice.id,
          department: department.name,
          channel: brokerInfo.mode,
          at: started,
          status: 'received',
        });

        await wait(department.delayMs);

        const finished = new Date().toISOString();
        store.recordDepartmentAction({
          id: createId('act'),
          department: department.name,
          departmentLabel: department.label,
          commandId: notice.id,
          sourceEventId: notice.sourceEventId,
          eventType: notice.eventType,
          severity: notice.severity,
          action: notice.actions && notice.actions[department.name] ? notice.actions[department.name] : `${department.label}执行对应预案。`,
          status: 'done',
          startedAt: started,
          finishedAt: finished,
          durationMs: Date.parse(finished) - Date.parse(started),
        });
      }),
      { id: `department-${department.name}`, ack: 'auto' }
    );
  }

  async function submitSensorEvent(input) {
    const event = normalizeSensorEvent(input);
    const preview = evaluateSensorEvent(event);
    const submittedAt = new Date().toISOString();
    const eventRecord = {
      ...event,
      acceptedAt: submittedAt,
      queueDestination: QUEUE_DESTINATION,
      previewSeverity: preview.severity,
      previewDepartments: preview.targetDepartments,
      status: 'queued',
    };
    const outbound = {
      direction: 'out',
      destination: QUEUE_DESTINATION,
      messageType: 'sensor_event',
      refId: event.id,
      channel: brokerInfo.mode,
      at: submittedAt,
      status: 'sent',
    };

    try {
      await broker.send(QUEUE_DESTINATION, JSON.stringify(event), {
        'content-type': 'application/json',
      });
      return {
        accepted: true,
        eventId: event.id,
        queue: QUEUE_DESTINATION,
        brokerMode: brokerInfo.mode,
        previewSeverity: preview.severity,
        previewDepartments: preview.targetDepartments,
      };
    } catch (error) {
      eventRecord.status = 'queue_failed';
      eventRecord.error = error.message;
      outbound.status = 'failed';
      outbound.error = error.message;
      throw error;
    } finally {
      store.recordSensorEvent(eventRecord);
      store.recordBrokerMessage(outbound);
    }
  }

  async function submitDemoScenario(input) {
    if (Array.isArray(input)) {
      const accepted = [];
      for (const item of input) {
        accepted.push(await submitSensorEvent(item));
      }
      return {
        scenario: 'custom',
        accepted,
      };
    }

    const scenarioName = typeof input === 'string' ? input : String(input?.scenario || 'mixed');
    const events = Array.isArray(input?.events) ? input.events : buildDemoEvents(scenarioName);
    const accepted = [];

    for (const item of events) {
      accepted.push(await submitSensorEvent(item));
    }

    return {
      scenario: scenarioName,
      accepted,
    };
  }

  function getStatus() {
    return {
      appName: config.appName,
      startedAt,
      brokerMode: brokerInfo.mode,
      brokerNote: brokerInfo.note,
      broker: broker.status(),
      counts: store.counts(),
      departments: DEPARTMENTS.map(({ name, label }) => ({ name, label })),
      queueDestination: QUEUE_DESTINATION,
      topicDestination: TOPIC_DESTINATION,
    };
  }

  function getSnapshot() {
    return {
      status: getStatus(),
      store: store.snapshot(),
    };
  }

  async function shutdown() {
    await waitForIdle();
    await broker.close();
  }

  return {
    submitSensorEvent,
    submitDemoScenario,
    getStatus,
    getSnapshot,
    waitForIdle,
    shutdown,
  };
}

module.exports = {
  createCampusSystem,
  QUEUE_DESTINATION,
  TOPIC_DESTINATION,
  DEPARTMENTS,
};
