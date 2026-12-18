const actions = new Map([
  ['home', () => home()],
  ['mine', () => home(true)],
  ['logout', () => logout()],
  ['refresh', () => runAction(async () => { await api.refresh(); home(mine); })],
  ['prev', () => { page--; rows(); }],
  ['next', () => { page++; rows(); }],
  ['new', createTicket],
  ['close', () => dlg.close()]
]);

document.addEventListener('click', event => {
  const target = event.target.closest('[data-action],[data-id],[data-filter]');
  if (!target) return;
  const {action, id, filter: selected} = target.dataset;
  if (action) actions.get(action)?.();
  if (id) runAction(() => details(Number(id)));
  if (selected !== undefined) {
    filter = Number(selected);
    page = 0;
    draw();
  }
});

document.addEventListener('keydown', event => {
  if (event.key === 'Enter' && event.target.matches('tr[data-id]')) event.target.click();
});
