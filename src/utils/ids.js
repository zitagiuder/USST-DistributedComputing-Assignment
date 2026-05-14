const { randomUUID } = require('node:crypto');

function createId(prefix) {
  return `${prefix}_${randomUUID().replace(/-/g, '').slice(0, 12)}`;
}

module.exports = { createId };

