const assert = require('node:assert/strict');

const {
  evaluateSensorEvent,
  buildEmergencyNotice,
  normalizeEventType,
  normalizeSeverity,
} = require('../src/domain/riskEngine');

const tests = [];

function test(name, fn) {
  tests.push({ name, fn });
}

test('normalizeEventType maps Chinese aliases', () => {
  assert.equal(normalizeEventType('水淹'), 'flood');
  assert.equal(normalizeEventType('极端天气'), 'extreme_weather');
});

test('normalizeSeverity maps Chinese aliases', () => {
  assert.equal(normalizeSeverity('严重'), 'critical');
  assert.equal(normalizeSeverity('中等'), 'medium');
});

test('flood event escalates to critical and targets all departments', () => {
  const decision = evaluateSensorEvent({
    id: 'evt-1',
    eventType: '水淹',
    location: '北校区地下车库',
  });

  assert.equal(decision.eventType, 'flood');
  assert.equal(decision.severity, 'critical');
  assert.deepEqual(decision.targetDepartments, ['security', 'medical', 'communications']);
});

test('power overload stays high and does not involve medical by default', () => {
  const decision = evaluateSensorEvent({
    id: 'evt-2',
    eventType: 'power_overload',
    location: '图书馆配电室',
  });

  assert.equal(decision.severity, 'high');
  assert.deepEqual(decision.targetDepartments, ['security', 'communications']);
});

test('emergency notice keeps correlation fields', () => {
  const decision = evaluateSensorEvent({
    id: 'evt-3',
    eventType: 'fire',
    location: '实验楼三层',
  });
  const notice = buildEmergencyNotice({
    id: 'evt-3',
    sensorId: 'FIRE-01',
    sensorType: 'smoke_detector',
    location: '实验楼三层',
  }, decision);

  assert.equal(notice.sourceEventId, 'evt-3');
  assert.equal(notice.severity, 'critical');
  assert.ok(notice.id.startsWith('cmd_'));
  assert.equal(notice.summary.includes('实验楼三层'), true);
});

(async () => {
  let failed = 0;

  for (const item of tests) {
    try {
      await item.fn();
      console.log(`ok - ${item.name}`);
    } catch (error) {
      failed += 1;
      console.error(`not ok - ${item.name}`);
      console.error(error);
    }
  }

  if (failed > 0) {
    process.exitCode = 1;
  } else {
    console.log(`pass ${tests.length}`);
  }
})();
