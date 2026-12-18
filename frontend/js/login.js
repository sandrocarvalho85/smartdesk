(() => {
  const form = document.querySelector('form');
  const email = document.querySelector('#email');
  const password = document.querySelector('#password');
  const submit = document.querySelector('#submit');
  function showDashboard(active) {
    document.querySelector('link[href="css/login.css"]').disabled = active;
    document.querySelector('link[href="css/styles.css"]').disabled = !active;
    $('#login').hidden = active;
    $('#dashboard').hidden = !active;
    $('aside').hidden = !active;
    document.title = active ? 'SmartDesk • Chamados' : 'SmartDesk • Acesso';
  }
  const message = document.querySelector('[role="alert"]');
  let session;
  let timer;

  window.logout = (reason = '') => {
    clearTimeout(timer);
    session = null;
    api.start(null);
    dlg.close();
    dlg.replaceChildren();
    $('#dashboard').replaceChildren();
    $('aside').replaceChildren();
    showDashboard(false);
    form.reset();
    form.hidden = false;
    message.textContent = reason;
    email.focus();
  };

  function checkExpiry() {
    if (session && Date.now() >= session.until) logout('Sessão expirada. Entre novamente.');
  }

  document.addEventListener('visibilitychange', checkExpiry);
  window.addEventListener('pagehide', () => logout());

  if (location.origin !== 'http://127.0.0.1:8080') {
    message.textContent = 'Inicie o servidor do frontend e abra http://127.0.0.1:8080/.';
    return;
  }
  submit.disabled = false;
  form.onsubmit = async event => {
    event.preventDefault();
    if (submit.disabled) return;
    submit.disabled = true;
    submit.textContent = 'Entrando…';
    message.textContent = '';
    const started = Date.now();
    try {
      const login = await fetch('/api/auth/login', {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({email: email.value.trim(), password: password.value})
      });
      if (login.status === 401) {
        message.textContent = 'E-mail ou senha inválidos.';
        password.focus();
        return;
      }
      if (!login.ok) throw new Error();
      const {accessToken, tokenType, expiresIn} = await login.json();
      if (!accessToken || tokenType !== 'Bearer' || !Number.isFinite(expiresIn)) throw new Error();
      const profile = await fetch('/api/users/me', {
        headers: {Authorization: 'Bearer ' + accessToken}
      });
      if (!profile.ok) throw new Error();
      const {id, role} = await profile.json();
      const until = started + expiresIn * 1000;
      if (!Number.isInteger(id) || !['USER', 'TECHNICIAN'].includes(role) || until <= Date.now()) {
        throw new Error();
      }
      session = {accessToken, until, id, role};
      api.start(session);
      timer = setTimeout(checkExpiry, until - Date.now());
      try {
        await api.refresh();
      } catch {
        if (session) logout('Não foi possível carregar os chamados. Verifique o Ticket Service.');
        return;
      }
      showDashboard(true);
      home();
    } catch {
      message.textContent = 'Não foi possível confirmar o acesso. Verifique o User Service e tente novamente.';
    } finally {
      password.value = '';
      submit.disabled = false;
      submit.textContent = 'Entrar';
    }
  };
})();
