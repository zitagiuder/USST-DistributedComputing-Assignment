const config = require('./config');
const { createCampusSystem } = require('./system');
const { createHttpServer } = require('./httpServer');

async function main() {
  const system = await createCampusSystem(config);
  const server = createHttpServer(system, config);

  server.listen(config.httpPort, '0.0.0.0', () => {
    const status = system.getStatus();
    console.log(`Campus warning system started on http://127.0.0.1:${config.httpPort}`);
    console.log(`Broker mode: ${status.brokerMode}`);
    console.log(`Queue: ${status.queueDestination}`);
    console.log(`Topic: ${status.topicDestination}`);
  });

  const shutdown = async (signal) => {
    console.log(`Received ${signal}, shutting down...`);
    server.close();
    await system.shutdown();
    process.exit(0);
  };

  process.on('SIGINT', () => {
    shutdown('SIGINT').catch((error) => {
      console.error(error);
      process.exit(1);
    });
  });

  process.on('SIGTERM', () => {
    shutdown('SIGTERM').catch((error) => {
      console.error(error);
      process.exit(1);
    });
  });
}

main().catch((error) => {
  console.error('Failed to start campus warning system:', error);
  process.exit(1);
});

