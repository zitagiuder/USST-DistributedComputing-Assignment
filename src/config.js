function toInt(value, fallback) {
  const parsed = Number.parseInt(value, 10);
  return Number.isFinite(parsed) ? parsed : fallback;
}

module.exports = {
  appName: 'campus-warning-system',
  httpPort: toInt(process.env.HTTP_PORT, 3000),
  broker: {
    mode: String(process.env.BROKER_MODE || 'auto').toLowerCase(),
    host: process.env.BROKER_HOST || '127.0.0.1',
    port: toInt(process.env.BROKER_PORT, 61613),
    login: process.env.BROKER_LOGIN || 'admin',
    passcode: process.env.BROKER_PASSCODE || 'admin',
    virtualHost: process.env.BROKER_VHOST || 'localhost',
    connectTimeoutMs: toInt(process.env.BROKER_CONNECT_TIMEOUT_MS, 3000),
    fallbackToMemory: process.env.BROKER_FALLBACK !== '0',
  },
};

