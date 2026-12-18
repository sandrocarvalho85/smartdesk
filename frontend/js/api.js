const api = (() => {
  let session;
  let tickets = [];
  let names = {};
  async function request(path, method = 'GET', data) {
    const current = session;
    if (!current) throw new Error();
    const headers = {Authorization: 'Bearer ' + current.accessToken};
    if (data) headers['Content-Type'] = 'application/json';
    const response = await fetch(path, {method, headers, body: JSON.stringify(data)});
    if (session !== current) throw new Error();
    if (response.status === 401) {
      logout('Sessão inválida ou expirada. Entre novamente.');
      throw new Error();
    }
    if (!response.ok) throw new Error(String(response.status));
    const result = await response.json();
    if (session !== current) throw new Error();
    return result;
  }
  return {
    request,
    start(user) { session = user; tickets = []; names = {}; },
    name(id) { return names[id]?.trim(); },
    get actor() { return session?.id; },
    technician() { return session?.role === 'TECHNICIAN'; },
    async refresh() {
      const current = session;
      const [result, participants] = await Promise.all([
        request('/api/tickets'),
        request('/api/users/display-names').catch(() => ({}))
      ]);
      if (current !== session) throw new Error();
      names = participants;
      tickets = result.sort((a,b) => b.id - a.id);
    },
    list(mine) { return mine ? tickets.filter(t => t.assigneeId === session.id) : tickets; }
  };
})();

let busy = false;
async function runAction(action) {
  if (busy) return;
  busy = true;
  try {
    await action();
  } catch (error) {
    if (!api.actor) return;
    const messages = {
      400: 'Confira os dados preenchidos.',
      403: 'Seu perfil não permite esta ação.',
      404: 'Chamado não encontrado.',
      409: 'O estado do chamado mudou. Atualize a lista.',
      503: 'Verificação do técnico indisponível.'
    };
    const text = messages[error.message] || 'Falha ao consultar o serviço. Atualize a lista antes de tentar novamente.';
    const alert = dlg.querySelector('[role=alert]');
    if (dlg.open && alert) alert.textContent = text;
    else modal('Atendimento', '<p>' + text + '</p>');
  } finally { busy = false; }
}
