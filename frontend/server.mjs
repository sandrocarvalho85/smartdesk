import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';

const host = '127.0.0.1:8080';
const listenAddress = process.env.FRONTEND_BIND || '127.0.0.1';
const usersUrl = process.env.USER_SERVICE_URL || 'http://127.0.0.1:8081';
const ticketsUrl = process.env.TICKET_SERVICE_URL || 'http://127.0.0.1:8082';
const assets = new Set(['/index.html', '/css/login.css', '/css/styles.css',
  '/js/login.js', '/js/app.js', '/js/dashboard.js', '/js/dialogs.js', '/js/api.js', '/js/ui.js']);
const types = {html: 'text/html', css: 'text/css', js: 'text/javascript'};

createServer(async (req, res) => {
  const fail = code => { res.writeHead(code); res.end(); };
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  if (req.headers.host !== host) return fail(403);
  const path = ['/', '/login.html'].includes(req.url) ? '/index.html' : req.url;
  if (req.method === 'GET' && assets.has(path)) {
    try {
      const file = await readFile(new URL('.' + path, import.meta.url));
      res.setHeader('Content-Type', types[path.split('.').pop()] + '; charset=utf-8');
      res.end(file);
    } catch { fail(404); }
    return;
  }
  const login = path === '/api/auth/login' && req.method === 'POST';
  const profile = ['/api/users/me', '/api/users/display-names'].includes(path) && req.method === 'GET';
  const tickets = (req.method === 'GET' && /^\/api\/tickets(?:\/[1-9]\d*(?:\/history)?)?$/.test(path))
    || (req.method === 'POST' && /^\/api\/tickets(?:\/[1-9]\d*\/assign)?$/.test(path))
    || (req.method === 'PATCH' && /^\/api\/tickets\/[1-9]\d*\/status$/.test(path));
  if (!login && !profile && !tickets) return fail(404);
  if (req.headers.origin && req.headers.origin !== 'http://' + host) return fail(403);
  const headers = {};
  let body;
  try {
    if (login || (path === '/api/tickets' && req.method === 'POST') || req.method === 'PATCH') {
      if (req.headers['content-type']?.split(';')[0] !== 'application/json') return fail(415);
      headers['Content-Type'] = 'application/json';
      const chunks = [];
      let size = 0;
      for await (const chunk of req) {
        size += chunk.length;
        if (size > 16384) return fail(413);
        chunks.push(chunk);
      }
      body = Buffer.concat(chunks);
    }
    if (!login && req.headers.authorization) {
      headers.Authorization = req.headers.authorization;
    }
    const response = await fetch(new URL(path, tickets ? ticketsUrl : usersUrl), {
      method: req.method, headers, body, redirect: 'error', signal: AbortSignal.timeout(8000)
    });
    if (!response.ok) return fail(response.status);
    const data = await response.json();
    res.setHeader('Content-Type', 'application/json');
    res.end(JSON.stringify(data));
  } catch { fail(502); }
}).listen(8080, listenAddress, () => console.log('SmartDesk Web http://' + host));
