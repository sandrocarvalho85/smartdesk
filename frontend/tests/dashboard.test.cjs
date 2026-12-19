const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { join } = require('node:path');
const { chromium } = require('playwright');


const root = join(__dirname, '..');
let browser;

before(async () => {
  const channel = process.env.SMARTDESK_BROWSER || (process.platform === 'win32' ? 'msedge' : 'chromium');
  browser = await chromium.launch(channel === 'chromium' ? {} : { channel });
});
after(async () => browser?.close());

function ticket(id, fields = {}) {
  return {
    id, title: 'Monitor ' + id, description: 'Sem imagem no monitor',
    requesterId: 1, assigneeId: null, status: 'OPEN', resolution: null,
    createdAt: '2026-01-01T10:00:00Z', ...fields
  };
}

// A fresh browser context per test. No request is forwarded to the network.
async function screen(t, options = {}) {
  const origin = options.origin || 'http://127.0.0.1:8080';
  const context = await browser.newContext({ serviceWorkers: 'block' });
  const page = await context.newPage();
  page.setDefaultTimeout(4000);
  const errors = [];
  const writes = [];
  const tickets = options.tickets ?? [ticket(1)];
  const tech = options.tech ?? false;
  const profile = tech ? {id: 3, role: 'TECHNICIAN'} : {id: 1, role: 'USER'};
  page.on('pageerror', error => errors.push(error.message));
  t.after(async () => {
    await context.close();
    assert.deepEqual(errors, []);
  });

  await context.route('**/*', async route => {
    const req = route.request();
    const url = new URL(req.url());
    const path = url.pathname;
    const method = req.method();
    const reply = (json, status = 200) => route.fulfill({ json, status });
    const unexpected = () => {
      errors.push(method + ' ' + path);
      return route.abort();
    };
    if (url.origin !== origin) return unexpected();
    if (path === '/') return route.fulfill({ path: join(root, 'index.html') });
    if (/^\/(css|js)\/[\w-]+\.(js|css)$/.test(path)) {
      return route.fulfill({ path: join(root, path) });
    }
    if (path === '/favicon.ico') return route.fulfill({ status: 204 });
    if (path === '/api/auth/login' && method === 'POST') {
      const body = req.postDataJSON();
      if (body.email !== 'test@example.test' || body.password !== 'fixture') return reply({}, 401);
      return reply({ accessToken: 'test-token', tokenType: 'Bearer', expiresIn: 900 });
    }
    if (req.headers().authorization !== 'Bearer test-token') return unexpected();
    if (path === '/api/users/me' && method === 'GET') return reply(profile);
    if (path === '/api/users/display-names' && method === 'GET') {
      return reply(options.names ?? {1: 'Ana Silva', 3: 'Carlos Lima'}, options.namesError || 200);
    }
    if (path === '/api/tickets' && method === 'GET') return reply(tickets, options.listError || 200);
    const data = req.postData() ? req.postDataJSON() : null;
    if (method !== 'GET') writes.push({ method, path, data });
    if (path === '/api/tickets' && method === 'POST') {
      const created = ticket(tickets.length + 1, data);
      tickets.push(created);
      return reply(created, 201);
    }
    const match = path.match(/^\/api\/tickets\/(\d+)(\/history|\/assign|\/status)?$/);
    if (!match) return unexpected();
    const item = tickets.find(row => row.id === Number(match[1]));
    if (!item) return reply({}, 404);
    const action = match[2];
    if (!action && method === 'GET') return reply(item);
    if (action === '/history' && method === 'GET') {
      const statuses = ['OPEN', 'IN_PROGRESS', 'RESOLVED'];
      return reply(statuses.slice(0, statuses.indexOf(item.status) + 1).map((newStatus, i) => ({
        newStatus, actorId: i ? item.assigneeId : item.requesterId, changedAt: item.createdAt
      })));
    }
    if (action === '/assign' && method === 'POST') {
      if (options.assignError) return reply({}, options.assignError);
      Object.assign(item, { status: 'IN_PROGRESS', assigneeId: 3 });
      return reply(item);
    }
    if (action === '/status' && method === 'PATCH') return reply(Object.assign(item, data));
    return unexpected();
  });

  await page.goto(origin);
  await page.fill('#email', 'test@example.test');
  await page.fill('#password', options.password ?? 'fixture');
  await page.click('#submit');
  if (options.password || options.listError) await page.waitForSelector('#login [role=alert]:not(:empty)');
  else await page.waitForSelector('#dashboard table');
  return { page, writes };
}

test('login reaches the dashboard on a different local port', async t => {
  const { page } = await screen(t, { origin: 'http://127.0.0.1:18080' });
  assert.ok(await page.isVisible('#dashboard table'));
});

test('invalid credentials keep login visible and clear the password', async t => {
  const { page } = await screen(t, { password: 'wrong' });
  assert.match(await page.textContent('[role=alert]'), /inválidos/);
  assert.equal(await page.inputValue('#password'), '');
  assert.ok(await page.isHidden('#dashboard'));
});

test('expired token during loading returns to login', async t => {
  const { page } = await screen(t, { listError: 401 });
  assert.match(await page.textContent('[role=alert]'), /expirada/);
  assert.ok(await page.isHidden('#dashboard'));
});

test('sign out clears the dashboard and the active account', async t => {
  const { page } = await screen(t);
  assert.match(await page.innerText('aside'), /Ana Silva/);
  await page.click('[data-action=logout]');
  assert.ok(await page.isVisible('#login'));
  assert.equal(await page.textContent('#dashboard'), '');
  assert.equal(await page.evaluate(() => api.actor), undefined);
});

test('requester opens a ticket with trimmed fields and no technician controls', async t => {
  const { page, writes } = await screen(t, { tickets: [] });
  assert.match(await page.innerText('#list'), /Nenhum chamado encontrado/);
  await page.click('#dashboard [data-action=new]');
  await page.fill('#subject', '  Monitor apagado  ');
  await page.fill('#desc', '  A tela fica preta.  ');
  await page.click('dialog form button');
  await page.waitForSelector('dialog .event');
  assert.deepEqual(writes, [{ method: 'POST', path: '/api/tickets',
    data: { title: 'Monitor apagado', description: 'A tela fica preta.' } }]);
  assert.match(await page.innerText('dialog'), /Chamado aberto/);
  assert.equal(await page.locator('#take, #solution').count(), 0);
});

test('whitespace-only ticket is rejected before sending', async t => {
  const { page, writes } = await screen(t);
  await page.click('#dashboard [data-action=new]');
  await page.fill('#subject', '      ');
  await page.fill('#desc', 'Texto para teste');
  await page.click('dialog form button');
  assert.match(await page.textContent('dialog [role=alert]'), /5 caracteres/);
  assert.deepEqual(writes, []);
});

test('technician claims and resolves a ticket with three history events', async t => {
  const { page, writes } = await screen(t, { tech: true });
  assert.equal(await page.locator('[data-action=new]').count(), 0);
  await page.click('tbody tr');
  await page.click('#take');
  await page.fill('#solution', '  Cabo substituído  ');
  await page.click('dialog form button');
  await page.waitForSelector('dialog .event:nth-child(3)');
  assert.deepEqual(writes, [
    { method: 'POST', path: '/api/tickets/1/assign', data: null },
    { method: 'PATCH', path: '/api/tickets/1/status', data: {status: 'RESOLVED', resolution: 'Cabo substituído'} }
  ]);
  assert.deepEqual(await page.locator('.event b').allTextContents(),
    ['Chamado aberto', 'Atendimento iniciado', 'Chamado resolvido']);
  assert.match(await page.innerText('dialog'), /Cabo substituído/);
  assert.equal(await page.locator('#solution').count(), 0);
});

test('technician sees only assigned tickets in Meus atendimentos', async t => {
  const { page } = await screen(t, { tech: true, tickets: [
    ticket(1), ticket(2, {status: 'IN_PROGRESS', assigneeId: 3}),
    ticket(3, {status: 'IN_PROGRESS', assigneeId: 4})
  ] });
  await page.click('aside [data-action=mine]');
  assert.deepEqual(await page.locator('tbody .ticket-title').allTextContents(), ['Monitor 2']);
  await page.click('aside [data-action=home]');
  await page.click('[data-id="3"]');
  await page.waitForSelector('dialog[open]');
  assert.equal(await page.locator('#take, #solution').count(), 0);
});

test('names, initials and history appear when opening with Enter', async t => {
  const { page } = await screen(t, { tickets: [ticket(1, {assigneeId: 3, status: 'IN_PROGRESS'})] });
  assert.match(await page.innerText('tbody'), /Carlos Lima/);
  assert.equal(await page.innerText('aside .avatar'), 'AS');
  await page.press('tbody tr', 'Enter');
  await page.waitForSelector('dialog .event');
  assert.match(await page.innerText('.timeline'), /Ana Silva.*Carlos Lima/s);
});

test('unavailable display names do not block access to tickets', async t => {
  const { page } = await screen(t, { namesError: 503 });
  assert.match(await page.innerText('aside'), /Conta #1/);
  assert.match(await page.innerText('tbody'), /Monitor 1/);
});

test('user-supplied names and titles are rendered as text', async t => {
  const text = '<b>Exemplo & teste</b>';
  const { page } = await screen(t, { names: {1: text}, tickets: [ticket(1, {title: text})] });
  assert.equal(await page.textContent('aside .person b'), text);
  assert.equal(await page.textContent('.ticket-title'), text);
  assert.equal(await page.locator('.ticket-title b').count(), 0);
});

test('search, ordering, status filter and pagination update visible rows', async t => {
  const tickets = Array.from({length: 7}, (_, i) => ticket(i + 1));
  Object.assign(tickets[0], {status: 'RESOLVED', assigneeId: 3});
  const { page } = await screen(t, {tickets});
  const titles = page.locator('tbody .ticket-title');
  assert.equal(await titles.count(), 6);
  await page.click('[data-action=next]');
  assert.deepEqual(await titles.allTextContents(), ['Monitor 1']);
  await page.click('[data-action=prev]');
  await page.selectOption('#order', { index: 1 });
  assert.equal(await titles.first().innerText(), 'Monitor 1');
  await page.fill('input[type=search]', 'MONITOR 5');
  assert.deepEqual(await titles.allTextContents(), ['Monitor 5']);
  await page.fill('input[type=search]', '');
  await page.selectOption('#status', { index: 3 });
  assert.deepEqual(await titles.allTextContents(), ['Monitor 1']);
  await page.click('[data-filter="1"]');
  assert.equal(await titles.count(), 6);
});

for (const [status, message] of [[403, /perfil/], [409, /estado/], [503, /indisponível/]]) {
  test('assignment error ' + status + ' leaves the ticket open', async t => {
    const { page } = await screen(t, { tech: true, assignError: status });
    await page.click('tbody tr');
    await page.click('#take');
    await page.waitForSelector('dialog #modal-title:text-is("Atendimento")');
    assert.match(await page.innerText('dialog'), message);
    assert.equal(await page.textContent('tbody .badge'), 'Aberto');
  });
}
