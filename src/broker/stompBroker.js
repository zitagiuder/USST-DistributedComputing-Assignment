const net = require('node:net');
const { EventEmitter } = require('node:events');

function isQueue(destination) {
  return destination.startsWith('/queue/');
}

function nowIso() {
  return new Date().toISOString();
}

function parseHeaders(lines) {
  const headers = {};
  for (const line of lines) {
    if (!line) continue;
    const index = line.indexOf(':');
    if (index < 0) continue;
    const key = line.slice(0, index).trim();
    const value = line.slice(index + 1);
    headers[key] = value;
  }
  return headers;
}

class StompBroker extends EventEmitter {
  constructor(config) {
    super();
    this.host = config.host;
    this.port = config.port;
    this.login = config.login;
    this.passcode = config.passcode;
    this.virtualHost = config.virtualHost || 'localhost';
    this.connectTimeoutMs = config.connectTimeoutMs || 3000;
    this.clientId = config.clientId || `campus-${process.pid}`;
    this.socket = null;
    this.connected = false;
    this.buffer = Buffer.alloc(0);
    this.subscriptionSeq = 0;
    this.subscriptions = new Map();
    this.connectPromise = null;
    this._resolveConnect = null;
    this._rejectConnect = null;
    this._connectTimer = null;
  }

  async connect() {
    if (this.connected) {
      return this.status();
    }

    if (this.connectPromise) {
      return this.connectPromise;
    }

    this.connectPromise = new Promise((resolve, reject) => {
      this._resolveConnect = resolve;
      this._rejectConnect = reject;
      this.socket = net.createConnection({ host: this.host, port: this.port });

      this.socket.once('connect', () => {
        this._writeFrame('CONNECT', {
          'accept-version': '1.2',
          host: this.virtualHost,
          login: this.login,
          passcode: this.passcode,
          'heart-beat': '0,0',
          'client-id': this.clientId,
        }, '');
      });

      this.socket.on('data', (chunk) => this._onData(chunk));
      this.socket.on('error', (error) => this._handleSocketError(error));
      this.socket.on('close', () => this._handleSocketClose());

      this._connectTimer = setTimeout(() => {
        this._handleSocketError(new Error(`Timed out connecting to ActiveMQ STOMP at ${this.host}:${this.port}`));
      }, this.connectTimeoutMs);
    }).finally(() => {
      this.connectPromise = null;
      this._resolveConnect = null;
      this._rejectConnect = null;
      if (this._connectTimer) {
        clearTimeout(this._connectTimer);
        this._connectTimer = null;
      }
    });

    return this.connectPromise;
  }

  async send(destination, body, headers = {}) {
    if (!this.connected) {
      throw new Error('ActiveMQ STOMP broker is not connected');
    }

    const payload = typeof body === 'string' ? body : JSON.stringify(body);
    const frameHeaders = {
      destination,
      'content-type': headers['content-type'] || headers.contentType || 'application/json',
      'content-length': Buffer.byteLength(payload, 'utf8'),
    };

    for (const [key, value] of Object.entries(headers)) {
      if (key === 'destination' || key === 'content-type' || key === 'contentType' || key === 'content-length') {
        continue;
      }
      frameHeaders[key] = value;
    }

    this._writeFrame('SEND', frameHeaders, payload);
    return {
      destination,
      deliveredTo: null,
      mode: 'stomp',
    };
  }

  async subscribe(destination, handler, headers = {}) {
    if (!this.connected) {
      throw new Error('ActiveMQ STOMP broker is not connected');
    }

    const id = headers.id || `sub-${++this.subscriptionSeq}`;
    this.subscriptions.set(id, {
      id,
      destination,
      handler,
      headers: { ...headers },
    });

    const frameHeaders = {
      id,
      destination,
      ack: headers.ack || 'auto',
    };

    for (const [key, value] of Object.entries(headers)) {
      if (key === 'id' || key === 'ack') {
        continue;
      }
      frameHeaders[key] = value;
    }

    this._writeFrame('SUBSCRIBE', frameHeaders, '');
    return {
      id,
      unsubscribe: () => this.unsubscribe(id),
    };
  }

  unsubscribe(id) {
    if (!this.connected) {
      return false;
    }

    if (!this.subscriptions.has(id)) {
      return false;
    }

    this.subscriptions.delete(id);
    this._writeFrame('UNSUBSCRIBE', { id }, '');
    return true;
  }

  close() {
    if (this.socket && !this.socket.destroyed) {
      try {
        this._writeFrame('DISCONNECT', {}, '');
      } catch (error) {
        // Ignore write errors during shutdown.
      }
      this.socket.end();
      this.socket.destroy();
    }
    this.connected = false;
    this.subscriptions.clear();
  }

  status() {
    return {
      mode: 'stomp',
      connected: this.connected,
      host: this.host,
      port: this.port,
      subscriptionCount: this.subscriptions.size,
    };
  }

  _writeFrame(command, headers, body) {
    if (!this.socket || this.socket.destroyed) {
      throw new Error('STOMP socket is not available');
    }

    const headerLines = [command];
    for (const [key, value] of Object.entries(headers)) {
      headerLines.push(`${key}:${value}`);
    }

    const frame = `${headerLines.join('\n')}\n\n${body}\0`;
    this.socket.write(frame, 'utf8');
  }

  _onData(chunk) {
    this.buffer = Buffer.concat([this.buffer, chunk]);

    while (true) {
      const nullIndex = this.buffer.indexOf(0);
      if (nullIndex < 0) {
        break;
      }

      const raw = this.buffer.slice(0, nullIndex);
      this.buffer = this.buffer.slice(nullIndex + 1);
      const frame = this._decodeFrame(raw);
      if (frame) {
        this._handleFrame(frame);
      }
    }
  }

  _decodeFrame(raw) {
    const text = raw.toString('utf8').replace(/^\n+/, '');
    if (!text.trim()) {
      return null;
    }

    const separator = text.indexOf('\n\n');
    const headerBlock = separator >= 0 ? text.slice(0, separator) : text;
    const body = separator >= 0 ? text.slice(separator + 2) : '';
    const lines = headerBlock.split('\n');
    const command = lines.shift().trim();
    const headers = parseHeaders(lines);

    return { command, headers, body };
  }

  _handleFrame(frame) {
    if (frame.command === 'CONNECTED') {
      this.connected = true;
      if (this._resolveConnect) {
        this._resolveConnect(this.status());
      }
      return;
    }

    if (frame.command === 'MESSAGE') {
      const subscriptionId = frame.headers.subscription;
      const subscription = this.subscriptions.get(subscriptionId);
      if (!subscription) {
        return;
      }

      const envelope = {
        destination: frame.headers.destination || subscription.destination,
        headers: frame.headers,
        body: frame.body,
        mode: 'stomp',
        receivedAt: nowIso(),
      };

      setImmediate(() => {
        Promise.resolve()
          .then(() => subscription.handler(frame.body, envelope))
          .catch((error) => {
            this.emit('error', error);
          });
      });
      return;
    }

    if (frame.command === 'ERROR') {
      const error = new Error(frame.body || 'ActiveMQ STOMP returned an error frame');
      error.frame = frame;
      this._handleSocketError(error);
    }
  }

  _handleSocketError(error) {
    if (this._connectTimer) {
      clearTimeout(this._connectTimer);
      this._connectTimer = null;
    }

    if (!this.connected && this._rejectConnect) {
      this._rejectConnect(error);
      this._resolveConnect = null;
      this._rejectConnect = null;
      if (this.socket && !this.socket.destroyed) {
        this.socket.destroy();
      }
      return;
    }

    this.emit('error', error);
  }

  _handleSocketClose() {
    this.connected = false;
    if (!this.connectPromise && this._rejectConnect) {
      this._rejectConnect(new Error('ActiveMQ STOMP socket closed before CONNECTED'));
      this._resolveConnect = null;
      this._rejectConnect = null;
    }
    this.emit('close');
  }
}

module.exports = { StompBroker };

