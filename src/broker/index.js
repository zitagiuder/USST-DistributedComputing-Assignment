const { StompBroker } = require('./stompBroker');
const { InMemoryBroker } = require('./inMemoryBroker');

async function createBroker(config) {
  const mode = String(config.mode || 'auto').toLowerCase();

  if (mode === 'memory') {
    const broker = new InMemoryBroker();
    await broker.connect();
    return {
      broker,
      mode: 'memory',
      note: 'memory broker forced by BROKER_MODE=memory',
    };
  }

  const stomp = new StompBroker(config);
  try {
    await stomp.connect();
    return {
      broker: stomp,
      mode: 'stomp',
      note: `connected to ActiveMQ STOMP at ${config.host}:${config.port}`,
    };
  } catch (error) {
    if (mode === 'stomp' || config.fallbackToMemory === false) {
      throw error;
    }

    const broker = new InMemoryBroker();
    await broker.connect();
    return {
      broker,
      mode: 'memory',
      note: `fallback to memory broker because ActiveMQ STOMP connect failed: ${error.message}`,
    };
  }
}

module.exports = { createBroker };

