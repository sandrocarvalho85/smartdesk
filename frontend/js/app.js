function switchProfile(id) {
  demo.switchTo(id);
  dlg.close();
  home();
}

const actions = new Map([
  ['home', () => home()],
  ['mine', () => home(true)],
  ['profiles', profiles],
  ['guide', guide],
  ['reset', resetDemo],
  ['confirmReset', () => { demo.reset(); dlg.close(); home(); }],
  ['ana', () => switchProfile(0)],
  ['carlos', () => switchProfile(1)],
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
  if (id) details(Number(id));
  if (selected !== undefined) {
    filter = Number(selected);
    page = 0;
    draw();
  }
});

document.addEventListener('keydown', event => {
  if (event.key === 'Enter' && event.target.matches('tr[data-id]')) event.target.click();
});

home();
