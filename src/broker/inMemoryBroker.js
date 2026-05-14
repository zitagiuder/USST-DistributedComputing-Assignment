function isQueue(destination) {
  return destination.startsWith('/queue/');
}

class InMemoryBroker {
  constructor() {
    this.connected = false;
    this.subscriptions = new Map();
    this.queueCursor = new Map();
    this.subscriptionSeq = 0;
  }

  async connect() {
    this.connected = true;
    return this.status();
  }

  async send(destination, body, headers = {}) {
    if (!this.connected) {
      throw new Error('In-memory broker is not connected');
    }

    const payload = typeof body === 'string' ? body : JSON.stringify(body);
    const recipients = this._resolveRecipients(destination);
    const envelope = {
      destination,
      headers: { ...headers },
      body: payload,
      mode: 'memory',
      sentAt: new Date().toISOString(),
    };

    for (const recipient of recipients) {
      setImmediate(() => {
        Promise.resolve()
          .then(() => recipient.handler(payload, envelope))
          .catch((error) => {
            console.error(`In-memory broker handler failed for ${destination}:`, error);
          });
      });
    }

    return {
      destination,
      deliveredTo: recipients.length,
      mode: 'memory',
    };
  }

  async subscribe(destination, handler, headers = {}) {
    if (!this.connected) {
      throw new Error('In-memory broker is not connected');
    }

    const id = headers.id || `sub-${++this.subscriptionSeq}`;
    const entry = {
      id,
      destination,
      handler,
      headers: { ...headers },
    };

    if (!this.subscriptions.has(destination)) {
      this.subscriptions.set(destination, []);
    }

    this.subscriptions.get(destination).push(entry);

    return {
      id,
      unsubscribe: () => this.unsubscribe(id),
    };
  }

  unsubscribe(id) {
    for (const [destination, list] of this.subscriptions.entries()) {
      const next = list.filter((item) => item.id !== id);
      if (next.length !== list.length) {
        if (next.length === 0) {
          this.subscriptions.delete(destination);
          this.queueCursor.delete(destination);
        } else {
          this.subscriptions.set(destination, next);
        }
        return true;
      }
    }
    return false;
  }

  _resolveRecipients(destination) {
    const list = this.subscriptions.get(destination) || [];
    if (list.length === 0) {
      return [];
    }

    if (isQueue(destination)) {
      const cursor = this.queueCursor.get(destination) || 0;
      const recipient = list[cursor % list.length];
      this.queueCursor.set(destination, (cursor + 1) % list.length);
      return [recipient];
    }

    return list.slice();
  }

  async close() {
    this.connected = false;
    this.subscriptions.clear();
    this.queueCursor.clear();
  }

  status() {
    let subscriptionCount = 0;
    for (const list of this.subscriptions.values()) {
      subscriptionCount += list.length;
    }

    return {
      mode: 'memory',
      connected: this.connected,
      subscriptionCount,
      destinations: Array.from(this.subscriptions.keys()),
    };
  }
}

module.exports = { InMemoryBroker };

