const assert = require('node:assert/strict');

const config = require('../src/config');
const { createCampusSystem } = require('../src/system');
const { createHttpServer } = require('../src/httpServer');

async function main() {
  const system = await createCampusSystem({
    ...config,
    broker: {
      ...config.broker,
      mode: 'memory',
    },
  });

  const server = createHttpServer(system, config);
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));

  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  try {
    const rootResponse = await fetch(`${baseUrl}/`);
    assert.equal(rootResponse.status, 200);
    assert.match(await rootResponse.text(), /校园极端事件预警中心/);

    const seedResponse = await fetch(`${baseUrl}/api/demo/seed`, {
      method: 'POST',
      headers: {
        'content-type': 'application/json',
      },
      body: JSON.stringify({ scenario: 'mixed' }),
    });
    assert.equal(seedResponse.status, 202);

    await system.waitForIdle(10000);

    const snapshotResponse = await fetch(`${baseUrl}/api/snapshot`);
    assert.equal(snapshotResponse.status, 200);
    const snapshot = await snapshotResponse.json();
    assert.equal(snapshot.store.sensorEvents.length, 3);
    assert.equal(snapshot.store.warningDecisions.length, 3);
    assert.ok(snapshot.store.departmentActions.length >= 5);
    assert.ok(snapshot.store.brokerMessages.length >= 10);

    const statusResponse = await fetch(`${baseUrl}/api/status`);
    assert.equal(statusResponse.status, 200);
    const status = await statusResponse.json();
    assert.equal(status.queueDestination, '/queue/campus.sensor.alerts');
    assert.equal(status.topicDestination, '/topic/campus.emergency.actions');

    console.log('pass - server smoke test');
  } finally {
    await system.shutdown();
    await new Promise((resolve) => server.close(resolve));
  }
}

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
