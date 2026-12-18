const paths={ticket:'M3 5h18v5a2 2 0 0 0 0 4v5H3v-5a2 2 0 0 0 0-4z M15 5v3m0 3v2m0 3v3',
  clock:'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0M12 7v5l3 2',
  check:'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0M8 12l3 3 5-6',
  inbox:'M3 13l3-9h12l3 9v6H3z M3 13h5l2 3h4l2-3h5',
  plus:'M12 5v14M5 12h14',
  arrow:'M9 6l6 6-6 6',
  back:'M15 6l-6 6 6 6',
  switch:'M3 7h17l-4-4M21 17H4l4 4',
  close:'M6 6l12 12M6 18L18 6',
  search:'M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0m-2 5 6 6',
  reset:'M4 10a8 8 0 1 1 1 7M4 4v6h6',
  user:'M16 8a4 4 0 1 1-8 0 4 4 0 1 1 8 0M4 20a8 6 0 0 1 16 0',
  help:'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0M9 9a3 3 0 1 1 4 3l-1 1m0 3v.1'};
const icon=k=>'<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="'+paths[k]+'"/></svg>';
const brand='<div class="brand row"><svg viewBox="0 0 36 36"><rect width="36" height="36" rx="11" fill="#5845dc"/><path d="M8 13l10-6 10 6-10 6z" fill="white"/><path d="M8 19l10 6 10-6M8 24l10 6 10-6" fill="none" stroke="#cbc5ff" stroke-width="2.4" stroke-linejoin="round"/></svg>SmartDesk</div>';
const $ = selector => document.querySelector(selector);
const dlg = $('dialog');
const accountName = id => id == null ? 'A definir' : esc(api.name(id) || 'Conta #' + Number(id));
const statusNames = ['Total', 'Aberto', 'Em atendimento', 'Resolvido'];
const icons = ['ticket', 'inbox', 'clock', 'check'];
const esc = s => String(s).replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');
const st = ticket => ['', 'OPEN', 'IN_PROGRESS', 'RESOLVED'].indexOf(ticket.status);
const when = time => new Date(time).toLocaleString('pt-BR', {
  day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit'
});
const badge = t => `<span class="badge" data-tone="${st(t)}">${statusNames[st(t)]}</span>`;
function initials(id) {
  const name = api.name(id);
  if (!name) return '?';
  const words = name.split(/\s+/);
  const last = words.length > 1 ? words.at(-1)[0] : '';
  return esc((words[0][0] + last).toUpperCase());
}
const avatar = i => `<span class="avatar" data-tone="${i===api.actor?2:0}">${initials(i)}</span>`;
const btn = (label, action, k='', cls='', variant='') =>
  `<button type="button" class="${cls}" data-variant="${variant}" data-action="${action}">${k?icon(k):''}${label}</button>`;
const arrow = (k, action, label, disabled=false) =>
  `<button type="button" aria-label="${label}" data-action="${action}" ${disabled?'disabled':''}>${icon(k)}</button>`;
