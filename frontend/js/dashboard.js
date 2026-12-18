const pageSize = 6;
let filter, page, sort, mine, q;

function home(assignedOnly = false) {
  mine = assignedOnly;
  filter = page = sort = 0;
  q = '';
  draw();
}

function draw() {
  const me = api.actor;
  const tech = api.technician();
  const title = tech ? (mine ? 'Meus atendimentos' : 'Todos os chamados') : 'Meus chamados';
  const create = btn('Novo chamado', 'new', 'plus', 'primary');
  const nav = btn(tech ? 'Todos os chamados' : title, 'home', 'ticket', mine ? '' : 'active')
    + (tech ? btn('Meus atendimentos', 'mine', 'user', mine ? 'active' : '') : btn('Novo chamado','new','plus'));
  const all = api.list(mine);
  const cards = ['Total de chamados','Abertos','Em atendimento','Resolvidos'].map((label,i) => {
    const count = all.filter(t => !i || st(t) === i).length;
    return `<button class="card" aria-pressed="${filter === i}" data-filter="${i}">
      <span>${label}<b>${count}</b></span><span class="symbol" data-tone="${i}">${icon(icons[i])}</span>
    </button>`;
  }).join('');
  $('aside').innerHTML = `${brand}<div class="cap">ATENDIMENTO</div>${nav}
    <div class="grow"></div>${btn('Atualizar','refresh','reset')}
    <div class="row person">${avatar(me)}
      <div><b>${accountName(me)}</b><small>${tech?'Técnico':'Solicitante'}</small></div>
    </div>`;
  $('#dashboard').innerHTML = `
    <header>
      <div class="mobile">${brand}</div>
      <div class="row crumb muted">${icon('ticket')} Atendimento ${icon('arrow')}<b>${title}</b></div>
      <div class="row"><span class="profile-role">${tech?"Técnico":"Solicitante"}</span>${btn("Sair","logout","switch","","outline")}</div>
    </header>
    <div class="wrap">
      <div class="title">
        <div><h1>${title}</h1><p>${accountName(me)}, ${tech?'acompanhe a fila de suporte.':'acompanhe suas solicitações de suporte.'}</p></div>
        ${tech?btn(mine?'Ver todos':'Meus atendimentos',mine?'home':'mine','','primary'):create}
      </div>
      <div class="cards">${cards}</div>
      <div class="panel">
        <div class="toolbar row">
          <div class="search">${icon('search')}<input type="search" aria-label="Buscar chamado" placeholder="Buscar por número ou título"></div>
          <select id="status" aria-label="Status">
            ${['Todos os status', ...statusNames.slice(1)].map(s=>'<option>'+s+'</option>').join('')}
          </select>
          <select id="order" aria-label="Ordenar"><option>Mais recentes</option><option>Mais antigos</option></select>
        </div>
        <div id="list"></div>
      </div>
      <div class="mobile between">${btn("Atualizar","refresh","reset")}</div>
    </div>`;
  const searchInput = $('input[type="search"]');
  const statusSelect = $('#status');
  const orderSelect = $('#order');
  searchInput.value = q;
  statusSelect.selectedIndex = filter;
  orderSelect.selectedIndex = sort;
  searchInput.oninput = e => { q = e.target.value; page = 0; rows(); };
  statusSelect.onchange = e => { filter = e.target.selectedIndex; page = 0; draw(); };
  orderSelect.onchange = e => { sort = e.target.selectedIndex; page = 0; rows(); };
  rows();
}

function ticketRow(t) {
  const i = api.technician() ? t.requesterId : t.assigneeId;
  const person = i === null ? '—' : '<div class="row">'+avatar(i)+accountName(i)+'</div>';
  return `<tr data-id="${t.id}" tabindex="0">
    <td class="muted">#${t.id}</td><td class="ticket-title">${esc(t.title)}</td>
    <td>${badge(t)}</td><td class="who">${person}</td>
    <td class="date muted">${when(t.createdAt)}</td><td class="muted">${icon('arrow')}</td>
  </tr>`;
}

function rows() {
  const results = api.list(mine).filter(t => (!filter || st(t) === filter)
    && ('#'+t.id+' '+t.title).toLowerCase().includes(q.trim().toLowerCase()));
  if (sort) results.reverse();
  const start = page * pageSize;
  const count = results.length;
  const empty = '<p class="empty">Nenhum chamado encontrado. '+btn('Limpar filtros',mine?'mine':'home')+'</p>';
  $('#list').innerHTML = `<table>
    <thead><tr><th>ID</th><th>Chamado</th><th>Status</th>
      <th class="who">${api.technician()?'Solicitante':'Técnico'}</th><th class="date">Abertura</th><th></th>
    </tr></thead>
    <tbody>${results.slice(start,start+pageSize).map(ticketRow).join('')}</tbody>
    </table>${count?'':empty}
    <footer><span>${count?start+1+'–'+Math.min(start+pageSize,count)+' de ':''}${count} chamados</span>
      <div class="row">${arrow('back','prev','Anterior',!page)}${page+1}${arrow('arrow','next','Próxima',start+pageSize>=count)}</div>
    </footer>`;
}
