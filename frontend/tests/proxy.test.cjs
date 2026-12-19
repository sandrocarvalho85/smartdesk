const { test } = require('node:test');
const assert = require('node:assert/strict');
const { createServer, get } = require('node:http');
const { once } = require('node:events');
const { spawn } = require('node:child_process');
const { join } = require('node:path');

async function listen(server) {
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  return server.address().port;
}

test('proxy on an alternate port', { timeout: 15000 }, async t => {
  const api = createServer((req, res) => {
    req.resume();
    if (req.method === 'POST' && req.url === '/api/tickets') {
      res.writeHead(201, { 'Content-Type': 'application/json' });
      res.end('{"id":1}');
    } else {
      res.writeHead(401);
      res.end('private details');
    }
  });
  const apiPort = await listen(api);
  t.after(() => { api.close(); api.closeAllConnections(); });
  const reservation = createServer();
  const port = await listen(reservation);
  reservation.close();
  await once(reservation, 'close');
  const origin = 'http://127.0.0.1:' + port;
  const server = spawn(process.execPath, [join(__dirname, '../server.mjs')], {
    env: { ...process.env, FRONTEND_BIND: '127.0.0.1', FRONTEND_PORT: String(port),
      FRONTEND_LISTEN_PORT: '', TICKET_SERVICE_URL: 'http://127.0.0.1:' + apiPort },
    stdio: ['ignore', 'pipe', 'inherit']
  });
  t.after(() => { server.kill(); });
  await once(server.stdout, 'data');
  const url = origin + '/api/tickets';
  await t.test('serves the page and preserves 201 and JSON', async () => {
    assert.equal((await fetch(origin)).status, 200);
    const response = await fetch(url, { method: 'POST', body: '{}',
      headers: { Origin: origin, 'Content-Type': 'application/json' } });
    assert.equal(response.status, 201);
    assert.deepEqual(await response.json(), { id: 1 });
  });
  await t.test('rejects unexpected origins and hosts', async () => {
    assert.equal((await fetch(url, { headers: { Origin: 'http://example.org' } })).status, 403);
    const response = await new Promise((resolve, reject) => {
      get(origin, { headers: { Host: 'example.org' } }, resolve).on('error', reject);
    });
    response.resume();
    assert.equal(response.statusCode, 403);
  });
  await t.test('keeps API error status and hides details', async () => {
    const response = await fetch(url);
    assert.equal(response.status, 401);
    assert.equal(await response.text(), '');
  });
});
