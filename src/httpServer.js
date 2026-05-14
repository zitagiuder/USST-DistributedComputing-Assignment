const http = require('node:http');
const fs = require('node:fs/promises');
const path = require('node:path');
const { URL } = require('node:url');

const WEB_ROOT = path.join(__dirname, 'web');

function json(res, statusCode, payload) {
  const body = JSON.stringify(payload, null, 2);
  res.writeHead(statusCode, {
    'content-type': 'application/json; charset=utf-8',
    'content-length': Buffer.byteLength(body, 'utf8'),
  });
  res.end(body);
}

function readJson(req) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];

    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > 1024 * 1024) {
        reject(new Error('Payload too large'));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });

    req.on('end', () => {
      if (chunks.length === 0) {
        resolve({});
        return;
      }

      const text = Buffer.concat(chunks).toString('utf8').trim();
      if (!text) {
        resolve({});
        return;
      }

      try {
        resolve(JSON.parse(text));
      } catch (error) {
        reject(new Error(`Invalid JSON body: ${error.message}`));
      }
    });

    req.on('error', reject);
  });
}

async function serveStatic(res, fileName, contentType) {
  const filePath = path.join(WEB_ROOT, fileName);
  const body = await fs.readFile(filePath);
  res.writeHead(200, {
    'content-type': contentType,
    'content-length': body.length,
  });
  res.end(body);
}

function createHttpServer(system, config) {
  return http.createServer(async (req, res) => {
    const url = new URL(req.url, `http://${req.headers.host || '127.0.0.1'}`);

    try {
      if (req.method === 'GET' && url.pathname === '/') {
        await serveStatic(res, 'dashboard.html', 'text/html; charset=utf-8');
        return;
      }

      if (req.method === 'GET' && url.pathname === '/styles.css') {
        await serveStatic(res, 'styles.css', 'text/css; charset=utf-8');
        return;
      }

      if (req.method === 'GET' && url.pathname === '/app.js') {
        await serveStatic(res, 'app.js', 'application/javascript; charset=utf-8');
        return;
      }

      if (req.method === 'GET' && url.pathname === '/api/status') {
        json(res, 200, system.getStatus());
        return;
      }

      if (req.method === 'GET' && url.pathname === '/api/snapshot') {
        json(res, 200, system.getSnapshot());
        return;
      }

      if (req.method === 'GET' && url.pathname === '/api/events') {
        json(res, 200, system.getSnapshot().store.sensorEvents);
        return;
      }

      if (req.method === 'GET' && url.pathname === '/api/decisions') {
        json(res, 200, system.getSnapshot().store.warningDecisions);
        return;
      }

      if (req.method === 'GET' && url.pathname === '/api/actions') {
        json(res, 200, system.getSnapshot().store.departmentActions);
        return;
      }

      if (req.method === 'POST' && url.pathname === '/api/sensors/report') {
        const body = await readJson(req);
        const result = await system.submitSensorEvent(body);
        json(res, 202, result);
        return;
      }

      if (req.method === 'POST' && url.pathname === '/api/demo/seed') {
        const body = await readJson(req);
        const result = await system.submitDemoScenario(body);
        json(res, 202, result);
        return;
      }

      json(res, 404, {
        error: 'Not Found',
        path: url.pathname,
      });
    } catch (error) {
      const statusCode = /missing|required|invalid/i.test(error.message) ? 400 : 500;
      json(res, statusCode, {
        error: error.message,
      });
    }
  });
}

module.exports = { createHttpServer };
