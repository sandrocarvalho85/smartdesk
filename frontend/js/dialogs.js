function modal(title, body) {
  dlg.innerHTML = `<div class="title"><h2 id="modal-title">${title}</h2>${arrow('close','close','Fechar')}</div>${body}`;
  if (!dlg.open) dlg.showModal();
  dlg.scrollTop = 0;
}

function createTicket() {
  if (api.technician()) return;
  modal('Novo chamado', `
    <p>Descreva o problema para a equipe de suporte.</p>
    <form>
      <label for="subject">Título</label>
      <input id="subject" required minlength="5" maxlength="150" placeholder="Ex.: Projetor sem imagem na sala 12">
      <label for="desc">Descrição</label>
      <textarea id="desc" required minlength="10" maxlength="4000" placeholder="O que aconteceu?"></textarea>
      <p role="alert"></p><button class="primary">Abrir chamado</button>
    </form>`);
  dlg.querySelector('form').onsubmit = e => {
    e.preventDefault();
    const title = $('#subject').value.trim(), desc = $('#desc').value.trim();
    if (title.length < 5 || desc.length < 10) {
      dlg.querySelector('[role=alert]').textContent = 'Use ao menos 5 caracteres no título e 10 na descrição.';
      return;
    }
    runAction(() => saveTicket('/api/tickets', 'POST', {title, description: desc}));
  };
}

async function saveTicket(path, method, data) {
  const ticket = await api.request(path, method, data);
  await api.refresh();
  home(mine);
  await details(ticket.id);
}

async function details(id) {
  const path = '/api/tickets/' + id;
  const [t, history] = await Promise.all([api.request(path), api.request(path + '/history')]);
  const labels = {OPEN: 'Chamado aberto', IN_PROGRESS: 'Atendimento iniciado', RESOLVED: 'Chamado resolvido'};
  const events = history.map(event => `<div class="event">
    <b>${labels[event.newStatus]}</b><small>${accountName(event.actorId)} · ${when(event.changedAt)}</small>
  </div>`).join('');
  let action = '';
  if (api.technician() && st(t) === 1) {
    action = '<button id="take" class="primary">Assumir chamado</button>';
  } else if (api.technician() && t.assigneeId === api.actor && st(t) === 2) {
    action = `<form><label for="solution">Solução aplicada</label>
      <textarea id="solution" required minlength="10" maxlength="4000" placeholder="Descreva como resolveu o problema"></textarea>
      <p role="alert"></p><button class="primary">Resolver chamado</button></form>`;
  }
  modal('Chamado #'+id, `${badge(t)}<h2 class="subject">${esc(t.title)}</h2><p>${esc(t.description)}</p>
    <p class="help">Solicitante: ${accountName(t.requesterId)} &nbsp; · &nbsp; Técnico: ${accountName(t.assigneeId)}</p>
    ${t.resolution?'<h3>Solução</h3><p>'+esc(t.resolution)+'</p>':''}
    <h3>Histórico</h3><div class="timeline">${events}</div>${action}`);
  const take = $('#take');
  if (take) take.onclick = () => {
    runAction(() => saveTicket(path + '/assign', 'POST'));
  };
  const form = dlg.querySelector('form');
  if (form) form.onsubmit = e => {
    e.preventDefault();
    const solution = $('#solution').value.trim();
    if (solution.length < 10) {
      dlg.querySelector('[role=alert]').textContent = 'Descreva a solução com pelo menos 10 caracteres.';
      return;
    }
    runAction(() => saveTicket(path + '/status', 'PATCH', {status: 'RESOLVED', resolution: solution}));
  };
}
