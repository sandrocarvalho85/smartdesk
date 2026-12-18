function modal(title, body) {
  dlg.innerHTML = `<div class="title"><h2 id="modal-title">${title}</h2>${arrow('close','close','Fechar')}</div>${body}`;
  if (!dlg.open) dlg.showModal();
  dlg.scrollTop = 0;
}

function profiles() {
  const options = [0,1].map(i => btn(
    avatar(i)+'<span>'+names[i]+'<small>'+(i?'Técnico • atender e resolver':'Solicitante • abrir e consultar')+'</small></span>',
    i?'carlos':'ana', '', '', 'outline choice'));
  modal('Trocar perfil','<p>Simulação local sem senha. Os chamados ficam disponíveis nesta aba até recarregar a página.</p>'+options.join(''));
}

function guide() {
  modal('Guia da demonstração', `
    <p>1. Como Ana, clique em Novo chamado e crie uma solicitação.</p>
    <p>2. Feche os detalhes e troque para Carlos. Abra o mesmo número e clique em Assumir chamado.</p>
    <p>3. Registre a solução e marque o chamado como resolvido.</p>
    <p>4. Volte para Ana e confira o histórico.</p>
    <p class="help">Dados fictícios. Nenhuma conexão com o SmartDesk real. Recarregar a página apaga as alterações.</p>`);
}

function resetDemo() {
  modal('Reiniciar demonstração?', '<p>Os chamados simulados voltarão ao estado inicial.</p>'
    + btn('Reiniciar demo','confirmReset','','primary'));
}

function createTicket() {
  if (demo.technician()) return;
  modal('Novo chamado', `
    <p>Descreva o problema para a equipe de suporte.</p>
    <form>
      <label for="subject">Título</label>
      <input id="subject" required minlength="5" maxlength="150" placeholder="Ex.: Projetor sem imagem na sala 12">
      <label for="desc">Descrição</label>
      <textarea id="desc" required minlength="10" maxlength="4000" placeholder="O que aconteceu?"></textarea>
      <p role="alert"></p><button class="primary">Abrir chamado</button>
    </form>`);
  $('form').onsubmit = e => {
    e.preventDefault();
    const title = $('#subject').value.trim(), desc = $('#desc').value.trim();
    if (title.length < 5 || desc.length < 10) {
      $('[role=alert]').textContent = 'Use ao menos 5 caracteres no título e 10 na descrição.';
      return;
    }
    const ticket = demo.open(title, desc);
    home();
    details(ticket.id);
  };
}

function details(id) {
  const t = demo.list(mine).find(t => t.id === id);
  if (!t) return;
  const labels = ['Chamado aberto','Atendimento iniciado','Chamado resolvido'];
  const events = t.events.map((n,i) => `<div class="event">
    <b>${labels[i]}</b><small>${names[i?t.tech:t.owner]} · ${when(n)}</small>
  </div>`).join('');
  let action = '';
  if (demo.technician() && st(t) === 1) {
    action = '<button id="take" class="primary">Assumir chamado</button>';
  } else if (demo.technician() && t.tech === demo.actor && st(t) === 2) {
    action = `<form><label for="solution">Solução aplicada</label>
      <textarea id="solution" required minlength="10" maxlength="4000" placeholder="Descreva como resolveu o problema"></textarea>
      <p role="alert"></p><button class="primary">Resolver chamado</button></form>`;
  }
  modal('Chamado #'+id, `${badge(t)}<h2 class="subject">${esc(t.title)}</h2><p>${esc(t.desc)}</p>
    <p class="help">Solicitante: ${names[t.owner]} &nbsp; · &nbsp; Técnico: ${names[t.tech]||'A definir'}</p>
    ${t.res?'<h3>Solução</h3><p>'+esc(t.res)+'</p>':''}
    <h3>Histórico</h3><div class="timeline">${events}</div>${action}`);
  const take = $('#take');
  if (take) take.onclick = () => {
    demo.claim(t);
    home();
    details(id);
  };
  const form = dlg.querySelector('form');
  if (form) form.onsubmit = e => {
    e.preventDefault();
    const solution = $('#solution').value.trim();
    if (solution.length < 10) {
      $('[role=alert]').textContent = 'Descreva a solução com pelo menos 10 caracteres.';
      return;
    }
    demo.resolve(t, solution);
    home();
    details(id);
  };
}
