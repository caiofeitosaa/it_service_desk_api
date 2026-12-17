// Single-page client for the IT Service Desk API, served by Spring Boot from /static.
// User data is always inserted with textContent (never innerHTML), so ticket text cannot inject HTML.

const LABELS = {
  status: { OPEN: 'Aberto', IN_PROGRESS: 'Em andamento', CLOSED: 'Fechado' },
  priority: { LOW: 'Baixa', MEDIUM: 'Média', HIGH: 'Alta', CRITICAL: 'Crítica' },
  role: { USER: 'Usuário', TECHNICIAN: 'Técnico', ADMIN: 'Administrador' },
};

// The API hides error details by default, so the client explains each status code itself.
const ERRORS = {
  400: 'Dados inválidos. Revise os campos.',
  401: 'Sua sessão expirou. Entre novamente.',
  403: 'Você não tem permissão para esta ação.',
  404: 'Registro não encontrado.',
  409: 'A operação conflita com o estado atual.',
  429: 'Muitas tentativas. Aguarde um pouco e tente de novo.',
};

const $ = (id) => document.getElementById(id);

let session = loadSession();
let tickets = [];
let users = [];

// ---------- Helpers ----------

// Creates an element, assigns DOM properties and appends children in one call.
function el(tag, props = {}, ...children) {
  const node = Object.assign(document.createElement(tag), props);
  node.append(...children.filter((child) => child != null));
  return node;
}

function badge(kind, value) {
  return el('span', { className: `badge ${kind}-${value.toLowerCase()}`, textContent: LABELS[kind][value] });
}

// The server stores UTC LocalDateTime values without a zone, so "Z" is added before converting to local time.
function formatDate(value) {
  if (!value) return '—';
  return new Date(value.slice(0, 23) + 'Z').toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' });
}

function toast(message, type = 'success') {
  const box = $('toast');
  box.textContent = message;
  box.className = `toast show ${type}`;
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => { box.className = 'toast'; }, 4000);
}

// ---------- Session ----------

// sessionStorage keeps the token only for this tab and drops it when the tab is closed.
function loadSession() {
  try {
    const saved = JSON.parse(sessionStorage.getItem('session'));
    return saved && saved.expiresAt > Date.now() ? saved : null;
  } catch {
    return null;
  }
}

function saveSession(value) {
  session = value;
  try { sessionStorage.setItem('session', JSON.stringify(value)); } catch { /* storage blocked: session lives in memory only */ }
}

function logout() {
  session = null;
  tickets = [];
  users = [];
  try { sessionStorage.removeItem('session'); } catch { /* nothing stored */ }
  document.querySelectorAll('dialog[open]').forEach((dialog) => dialog.close());
  render();
}

// Wraps fetch: adds the bearer token, turns HTTP errors into readable messages and logs out on 401.
async function api(path, { method = 'GET', body, errors = {} } = {}) {
  const headers = {};
  if (body) headers['Content-Type'] = 'application/json';
  if (session) headers.Authorization = `Bearer ${session.token}`;

  let response;
  try {
    response = await fetch(path, { method, headers, body: body ? JSON.stringify(body) : undefined });
  } catch {
    throw new Error('Não foi possível conectar ao servidor.');
  }

  if (response.status === 401 && session) {
    logout();
    throw new Error(ERRORS[401]);
  }
  if (!response.ok) {
    throw new Error(errors[response.status] || ERRORS[response.status] || 'Erro inesperado. Tente novamente.');
  }
  return response.status === 204 ? null : response.json();
}

// Handles a form submit: blocks double submits and shows any error as a toast.
function onSubmit(form, handler) {
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const button = form.querySelector('[type=submit]');
    button.disabled = true;
    try {
      await handler(Object.fromEntries(new FormData(form)));
    } catch (error) {
      toast(error.message, 'error');
    } finally {
      button.disabled = false;
    }
  });
}

// ---------- Authentication ----------

async function login(credentials) {
  const response = await api('/auth/login', {
    method: 'POST',
    body: credentials,
    errors: { 401: 'E-mail ou senha incorretos.' },
  });
  saveSession({
    token: response.accessToken,
    expiresAt: Date.now() + response.expiresIn * 1000,
    user: response.user,
  });
  render();
}

document.querySelectorAll('[data-auth-tab]').forEach((tab) => {
  tab.addEventListener('click', () => {
    const isLogin = tab.dataset.authTab === 'login';
    $('login-form').hidden = !isLogin;
    $('register-form').hidden = isLogin;
    document.querySelectorAll('[data-auth-tab]').forEach((other) => other.classList.toggle('active', other === tab));
  });
});

onSubmit($('login-form'), async (data) => {
  await login(data);
  $('login-form').reset();
});

// After registering, the user is signed in right away with the same credentials.
onSubmit($('register-form'), async (data) => {
  await api('/auth/register', {
    method: 'POST',
    body: data,
    errors: { 409: 'Este e-mail já está cadastrado.' },
  });
  await login({ email: data.email, password: data.password });
  $('register-form').reset();
  toast('Conta criada. Bem-vindo!');
});

$('logout').addEventListener('click', logout);

// The account menu closes after picking an item or clicking anywhere else.
document.addEventListener('click', (event) => {
  if (!event.target.closest('summary')) $('session').open = false;
});

$('edit-name').addEventListener('click', () => {
  $('name-form').elements.name.value = session.user.name;
  $('name-dialog').showModal();
});

// Every role can rename itself; tickets are reloaded so they show the new name.
onSubmit($('name-form'), async (data) => {
  const updated = await api('/users/me', { method: 'PUT', body: data });
  saveSession({ ...session, user: updated });
  $('user-name').textContent = updated.name;
  users = users.map((u) => (u.id === updated.id ? updated : u));
  renderUsers();
  loadTickets();
  $('name-dialog').close();
  toast('Nome atualizado.');
});

$('edit-password').addEventListener('click', () => $('password-dialog').showModal());

onSubmit($('password-form'), async (data) => {
  await api('/users/me/password', {
    method: 'PUT',
    body: data,
    errors: { 400: 'Senha atual incorreta ou nova senha inválida.' },
  });
  $('password-form').reset();
  $('password-dialog').close();
  toast('Senha alterada.');
});

// ---------- Views ----------

function render() {
  const user = session?.user;
  $('auth-view').hidden = Boolean(user);
  $('app-view').hidden = !user;
  $('session').hidden = !user;
  if (!user) return;

  $('user-name').textContent = user.name;
  $('user-role').replaceWith(Object.assign(badge('role', user.role), { id: 'user-role' }));
  $('users-tab').hidden = user.role !== 'ADMIN';
  showView('tickets');
  // Admins also need the user list to assign tickets to a technician.
  if (user.role === 'ADMIN') loadUsers();
}

function showView(name) {
  $('tickets-view').hidden = name !== 'tickets';
  $('users-view').hidden = name !== 'users';
  document.querySelectorAll('[data-view]').forEach((tab) => tab.classList.toggle('active', tab.dataset.view === name));
  if (name === 'tickets') loadTickets();
  else loadUsers();
}

document.querySelectorAll('[data-view]').forEach((tab) => {
  tab.addEventListener('click', () => showView(tab.dataset.view));
});

// Dialogs close on their "Fechar/Cancelar" buttons and on a click outside the box.
document.querySelectorAll('dialog').forEach((dialog) => {
  dialog.addEventListener('click', (event) => { if (event.target === dialog) dialog.close(); });
});
document.querySelectorAll('[data-close]').forEach((button) => {
  button.addEventListener('click', () => button.closest('dialog').close());
});

// ---------- Tickets ----------

async function loadTickets() {
  $('tickets-empty').textContent = 'Carregando…';
  $('tickets-empty').hidden = false;
  try {
    tickets = await api('/tickets');
    renderTickets();
  } catch (error) {
    toast(error.message, 'error');
  }
}

// Filtering and search run in the browser over the list already loaded.
function renderTickets() {
  const filter = $('status-filter').value;
  const query = $('search').value.trim().toLowerCase();
  const visible = tickets
    .filter((t) => filter === 'ALL' || (filter === 'ACTIVE' ? t.status !== 'CLOSED' : t.status === filter))
    .filter((t) => t.title.toLowerCase().includes(query))
    .sort((a, b) => b.id - a.id);

  // The title is a button so the row can also be opened with the keyboard; its click bubbles to the row.
  $('ticket-rows').replaceChildren(...visible.map((t) => el('tr', { onclick: () => openDetail(t) },
    el('td', { className: 'hide-mobile', textContent: `#${t.id}` }),
    el('td', {}, el('button', { className: 'link', type: 'button', textContent: t.title })),
    el('td', {}, badge('priority', t.priority)),
    el('td', {}, badge('status', t.status)),
    el('td', { className: 'hide-mobile', textContent: t.requesterName }),
    el('td', { textContent: t.technicianName ?? '—' }),
    el('td', { className: 'hide-mobile', textContent: formatDate(t.createdDateTime) }),
  )));

  $('tickets-empty').textContent = 'Nenhum chamado encontrado.';
  $('tickets-empty').hidden = visible.length > 0;
}

$('search').addEventListener('input', renderTickets);
$('status-filter').addEventListener('change', renderTickets);
$('refresh').addEventListener('click', loadTickets);
$('new-ticket').addEventListener('click', () => $('ticket-dialog').showModal());

onSubmit($('ticket-form'), async (data) => {
  const created = await api('/tickets', { method: 'POST', body: data });
  tickets.push(created);
  renderTickets();
  $('ticket-form').reset();
  $('ticket-dialog').close();
  toast(`Chamado #${created.id} aberto.`);
});

function openDetail(ticket) {
  renderDetail(ticket);
  $('detail-dialog').showModal();
}

// Shows the ticket and only the actions the API allows for the current role.
function renderDetail(t) {
  const me = session.user;
  const isAdmin = me.role === 'ADMIN';
  const info = (label, value) => [el('dt', { textContent: label }), el('dd', { textContent: value })];

  const parts = [
    el('h2', { id: 'detail-title', textContent: `#${t.id} · ${t.title}` }),
    el('div', { className: 'badges' }, badge('status', t.status), badge('priority', t.priority)),
    el('p', { className: 'description', textContent: t.description }),
    el('dl', {},
      ...info('Solicitante', t.requesterName),
      ...info('Técnico', t.technicianName ?? 'Não atribuído'),
      ...info('Aberto em', formatDate(t.createdDateTime)),
      ...info('Fechado em', formatDate(t.closedDateTime)),
    ),
  ];

  const actions = el('div', { className: 'actions' });

  if (me.role !== 'USER' && t.status !== 'CLOSED') {
    if (t.technicianId !== me.id) {
      actions.append(el('button', {
        className: 'btn-primary',
        type: 'button',
        textContent: 'Assumir chamado',
        onclick: () => updateTicket(t.id, 'assign', null, 'Chamado assumido.'),
      }));
    }

    const staff = users.filter((u) => u.role !== 'USER' && !u.disabled && u.id !== t.technicianId);
    if (isAdmin && staff.length) {
      const select = el('select', { ariaLabel: 'Técnico' },
        ...staff.map((u) => el('option', { value: u.id, textContent: `${u.name} (${LABELS.role[u.role]})` })));
      actions.append(el('div', { className: 'inline' }, select, el('button', {
        className: 'btn-secondary',
        type: 'button',
        textContent: 'Atribuir',
        onclick: () => updateTicket(t.id, 'assign', { technicianId: Number(select.value) }, 'Técnico atribuído.'),
      })));
    }
  }

  if (isAdmin || t.technicianId === me.id) {
    const select = el('select', { ariaLabel: 'Novo status' },
      ...Object.entries(LABELS.status).map(([value, label]) =>
        el('option', { value, textContent: label, selected: value === t.status })));
    actions.append(el('div', { className: 'inline' }, select, el('button', {
      className: 'btn-secondary',
      type: 'button',
      textContent: 'Atualizar status',
      onclick: () => updateTicket(t.id, 'status', { status: select.value }, 'Status atualizado.'),
    })));
  }

  if (actions.children.length) parts.push(el('h3', { textContent: 'Ações' }), actions);

  const text = el('textarea', { name: 'text', required: true, maxLength: 2000, ariaLabel: 'Novo comentário', placeholder: 'Escreva um comentário…' });
  const form = el('form', { className: 'actions' }, text,
    el('button', { className: 'btn-primary', type: 'submit', textContent: 'Comentar' }));
  onSubmit(form, async (data) => {
    await api(`/tickets/${t.id}/comments`, { method: 'POST', body: data });
    form.reset();
    await loadComments(t.id);
  });
  parts.push(el('h3', { textContent: 'Comentários' }), el('ul', { id: 'comments', className: 'comments' }), form);

  $('detail').replaceChildren(...parts);
  loadComments(t.id);
}

async function loadComments(ticketId) {
  try {
    const comments = await api(`/tickets/${ticketId}/comments`);
    // Chat layout: your own messages sit on the right, and the list opens at the newest one.
    const list = $('comments');
    list.replaceChildren(...(comments.length ? comments.map((c) => el('li', { className: c.authorId === session.user.id ? 'mine' : '' },
      el('small', { textContent: `${c.authorName} (${LABELS.role[c.authorRole]}) · ${formatDate(c.createdDateTime)}` }),
      el('p', { textContent: c.text }),
    )) : [el('li', { className: 'empty', textContent: 'Nenhum comentário ainda.' })]));
    list.scrollTop = list.scrollHeight;
  } catch (error) {
    toast(error.message, 'error');
  }
}

async function updateTicket(id, action, body, message) {
  try {
    const updated = await api(`/tickets/${id}/${action}`, { method: 'PUT', body });
    tickets = tickets.map((t) => (t.id === id ? updated : t));
    renderTickets();
    renderDetail(updated);
    toast(message);
  } catch (error) {
    toast(error.message, 'error');
  }
}

// ---------- Users (admin only) ----------

async function loadUsers() {
  try {
    users = await api('/admin/users');
    renderUsers();
  } catch (error) {
    toast(error.message, 'error');
  }
}

// Other accounts get a role selector; your own role is shown read-only (the API blocks changing it).
function renderUsers() {
  const me = session.user;
  $('user-rows').replaceChildren(...users.map((u) => el('tr', { className: u.disabled ? 'disabled' : '' },
    el('td', { textContent: u.disabled ? `${u.name} (desativado)` : u.name }),
    el('td', { textContent: u.email }),
    el('td', {}, u.id === me.id ? badge('role', u.role) : roleSelect(u)),
    el('td', {}, u.id === me.id ? null : el('div', { className: 'inline' },
      el('button', {
        className: 'btn-secondary',
        type: 'button',
        textContent: u.disabled ? 'Reativar' : 'Desativar',
        ariaLabel: `${u.disabled ? 'Reativar' : 'Desativar'} ${u.name}`,
        onclick: () => toggleDisabled(u),
      }),
      el('button', {
        className: 'btn-danger',
        type: 'button',
        textContent: 'Excluir',
        ariaLabel: `Excluir ${u.name}`,
        onclick: () => deleteUser(u),
      }),
    )),
  )));
}

// Disabling cuts access at once and sends the account's in-progress tickets back to the queue.
async function toggleDisabled(user) {
  const disabled = !user.disabled;
  if (disabled && !confirm(`Desativar a conta de ${user.name}? Os chamados atribuídos a ela voltam para a fila.`)) return;
  try {
    const updated = await api(`/admin/users/${user.id}/disabled`, { method: 'PUT', body: { disabled } });
    users = users.map((u) => (u.id === updated.id ? updated : u));
    renderUsers();
    toast(`${updated.name} ${disabled ? 'desativado' : 'reativado'}.`);
  } catch (error) {
    toast(error.message, 'error');
  }
}

// Accounts with ticket history are refused by the API (409) so it is kept; they can be disabled instead.
async function deleteUser(user) {
  if (!confirm(`Excluir a conta de ${user.name} (${user.email})? Esta ação não pode ser desfeita.`)) return;
  try {
    await api(`/admin/users/${user.id}`, {
      method: 'DELETE',
      errors: { 409: 'Este usuário tem histórico de chamados e não pode ser excluído. Desative a conta.' },
    });
    users = users.filter((u) => u.id !== user.id);
    renderUsers();
    toast(`${user.name} excluído.`);
  } catch (error) {
    toast(error.message, 'error');
  }
}

// Changing the selector saves right away; on failure it goes back to the saved role.
function roleSelect(user) {
  const select = el('select', { ariaLabel: `Perfil de ${user.name}` },
    ...Object.entries(LABELS.role).map(([value, label]) =>
      el('option', { value, textContent: label, selected: value === user.role })));

  select.addEventListener('change', async () => {
    select.disabled = true;
    try {
      const updated = await api(`/admin/users/${user.id}/role`, { method: 'PUT', body: { role: select.value } });
      users = users.map((u) => (u.id === updated.id ? updated : u));
      user = updated;
      toast(`${updated.name} agora é ${LABELS.role[updated.role]}.`);
    } catch (error) {
      select.value = user.role;
      toast(error.message, 'error');
    } finally {
      select.disabled = false;
    }
  });
  return select;
}

onSubmit($('user-form'), async (data) => {
  const created = await api('/admin/users', {
    method: 'POST',
    body: data,
    errors: { 409: 'Este e-mail já está cadastrado.' },
  });
  users.push(created);
  renderUsers();
  $('user-form').reset();
  toast(`${LABELS.role[created.role]} ${created.name} criado.`);
});

render();
