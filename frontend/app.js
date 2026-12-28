(() => {
  'use strict';

  // ------------------------------------------------------------------ helpers
  const $ = (sel) => document.querySelector(sel);
  const esc = (v) => String(v ?? '').replace(/[&<>"']/g,
    (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

  const state = {
    token: sessionStorage.getItem('token'),
    user: JSON.parse(sessionStorage.getItem('user') || 'null'),
    users: [],
    devices: [],
  };

  function toast(message, isError = false) {
    const t = $('#toast');
    t.textContent = message;
    t.className = 'show' + (isError ? ' error' : '');
    clearTimeout(toast.timer);
    toast.timer = setTimeout(() => { t.className = ''; }, 3500);
  }

  // All calls go through the reverse proxy (same origin); the JWT is sent as Bearer token.
  async function api(path, method = 'GET', body) {
    const headers = { 'Content-Type': 'application/json' };
    if (state.token) headers.Authorization = 'Bearer ' + state.token;
    const res = await fetch(path, { method, headers, body: body ? JSON.stringify(body) : undefined });
    if (res.status === 401 && state.token) {
      logout();
      throw new Error('Session expired - please login again');
    }
    const text = await res.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch (e) { /* not JSON */ }
    if (!res.ok) throw new Error((data && data.message) || ('Request failed (HTTP ' + res.status + ')'));
    return data;
  }

  const run = (fn) => async (...args) => {
    try { await fn(...args); } catch (e) { toast(e.message, true); }
  };

  // --------------------------------------------------------------------- view
  function show(sel, on) { $(sel).hidden = !on; }

  function render() {
    const logged = !!state.user;
    const isAdmin = logged && state.user.role === 'ADMIN';
    show('#topbar', logged);
    show('#login-view', !logged);
    show('#admin-view', isAdmin);
    show('#client-view', logged && !isAdmin);
    if (!logged) return;
    $('#who').textContent = state.user.username + ' (' + state.user.role + ')';
    if (isAdmin) loadAdmin(); else loadMyDevices();
  }

  function logout() {
    sessionStorage.clear();
    state.token = null;
    state.user = null;
    state.users = [];
    state.devices = [];
    render();
  }

  function setSession(data) {
    state.token = data.token;
    state.user = { id: data.userId, username: data.username, role: data.role };
    sessionStorage.setItem('token', state.token);
    sessionStorage.setItem('user', JSON.stringify(state.user));
    render();
  }

  // -------------------------------------------------------------- login / register
  $('#login-form').addEventListener('submit', run(async (e) => {
    e.preventDefault();
    const data = await api('/auth/login', 'POST', {
      username: $('#login-username').value.trim(),
      password: $('#login-password').value,
    });
    $('#login-form').reset();
    setSession(data);
  }));

  $('#register-form').addEventListener('submit', run(async (e) => {
    e.preventDefault();
    const age = $('#reg-age').value;
    const username = $('#reg-username').value.trim();
    const password = $('#reg-password').value;
    await api('/auth/register', 'POST', {
      username, password,
      name: $('#reg-name').value.trim(),
      email: $('#reg-email').value.trim() || null,
      address: $('#reg-address').value.trim() || null,
      age: age === '' ? null : Number(age),
    });
    $('#register-form').reset();
    toast('Account created');
    setSession(await api('/auth/login', 'POST', { username, password }));
  }));

  function toggleAuthForms(register) {
    show('#login-form', !register);
    show('#register-form', register);
    $('#auth-title').textContent = register ? 'Create account' : 'Sign in';
  }
  $('#show-register').addEventListener('click', (e) => { e.preventDefault(); toggleAuthForms(true); });
  $('#show-login').addEventListener('click', (e) => { e.preventDefault(); toggleAuthForms(false); });
  $('#logout-btn').addEventListener('click', logout);

  // ------------------------------------------------------------------- admin tabs
  document.querySelectorAll('.tab').forEach((btn) => btn.addEventListener('click', () => {
    document.querySelectorAll('.tab').forEach((b) => b.classList.toggle('active', b === btn));
    document.querySelectorAll('.panel').forEach((p) => { p.hidden = p.id !== btn.dataset.tab; });
  }));

  const loadAdmin = run(async () => { await loadUsers(); await loadDevices(); });

  // ------------------------------------------------------------------------ users
  async function loadUsers() {
    state.users = await api('/api/users');
    const body = $('#users-body');
    if (!state.users.length) {
      body.innerHTML = '<tr><td colspan="6" class="empty">No users</td></tr>';
    } else {
      body.innerHTML = state.users.map((u) => `
        <tr>
          <td>${esc(u.username)}</td><td>${esc(u.name)}</td><td>${esc(u.email)}</td><td>${esc(u.age)}</td>
          <td><span class="badge ${u.role === 'ADMIN' ? 'admin' : ''}">${esc(u.role)}</span></td>
          <td class="row-actions">
            <button class="small secondary" data-action="edit-user" data-id="${esc(u.id)}">Edit</button>
            <button class="small danger" data-action="delete-user" data-id="${esc(u.id)}">Delete</button>
          </td>
        </tr>`).join('');
    }
    renderDevices(); // the "assigned to" dropdowns depend on the users list
  }

  function clearUserForm() {
    $('#user-form').reset();
    $('#u-id').value = '';
    $('#u-username').disabled = false;
    $('#user-form-title').textContent = 'Add user';
  }

  $('#u-cancel').addEventListener('click', clearUserForm);

  $('#user-form').addEventListener('submit', run(async (e) => {
    e.preventDefault();
    const id = $('#u-id').value;
    const age = $('#u-age').value;
    const body = {
      username: $('#u-username').value.trim(),
      name: $('#u-name').value.trim(),
      email: $('#u-email').value.trim() || null,
      address: $('#u-address').value.trim() || null,
      age: age === '' ? null : Number(age),
      role: $('#u-role').value,
      password: $('#u-password').value || null,
    };
    if (id) await api('/api/users/' + id, 'PUT', body); else await api('/api/users', 'POST', body);
    toast(id ? 'User updated' : 'User created');
    clearUserForm();
    await loadUsers();
  }));

  $('#users-body').addEventListener('click', run(async (e) => {
    const btn = e.target.closest('button');
    if (!btn) return;
    const id = btn.dataset.id;
    if (btn.dataset.action === 'edit-user') {
      const u = state.users.find((x) => x.id === id);
      $('#u-id').value = u.id;
      $('#u-username').value = u.username;
      $('#u-name').value = u.name;
      $('#u-email').value = u.email || '';
      $('#u-address').value = u.address || '';
      $('#u-age').value = u.age ?? '';
      $('#u-role').value = u.role;
      $('#u-password').value = '';
      $('#u-password').placeholder = 'leave empty to keep';
      $('#user-form-title').textContent = 'Edit user';
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } else if (btn.dataset.action === 'delete-user') {
      if (!confirm('Delete this user? Their devices will become unassigned.')) return;
      await api('/api/users/' + id, 'DELETE');
      toast('User deleted');
      await loadUsers();
      await loadDevices();
    }
  }));

  // ---------------------------------------------------------------------- devices
  async function loadDevices() {
    state.devices = await api('/api/devices');
    renderDevices();
  }

  function renderDevices() {
    const body = $('#devices-body');
    if (!state.devices.length) {
      body.innerHTML = '<tr><td colspan="6" class="empty">No devices</td></tr>';
      return;
    }
    body.innerHTML = state.devices.map((d) => {
      const options = '<option value="">- unassigned -</option>' + state.users.map((u) =>
        `<option value="${esc(u.id)}" ${u.id === d.userId ? 'selected' : ''}>${esc(u.username)}</option>`).join('');
      return `
        <tr>
          <td>${esc(d.name)}</td><td>${esc(d.description)}</td><td>${esc(d.manufacturer)}</td><td>${esc(d.maxConsumption)}</td>
          <td><select data-action="assign" data-id="${esc(d.id)}">${options}</select></td>
          <td class="row-actions">
            <button class="small secondary" data-action="edit-device" data-id="${esc(d.id)}">Edit</button>
            <button class="small danger" data-action="delete-device" data-id="${esc(d.id)}">Delete</button>
          </td>
        </tr>`;
    }).join('');
  }

  function clearDeviceForm() {
    $('#device-form').reset();
    $('#d-id').value = '';
    $('#d-user').value = '';
    $('#device-form-title').textContent = 'Add device';
  }

  $('#d-cancel').addEventListener('click', clearDeviceForm);

  $('#device-form').addEventListener('submit', run(async (e) => {
    e.preventDefault();
    const id = $('#d-id').value;
    const body = {
      name: $('#d-name').value.trim(),
      description: $('#d-description').value.trim() || null,
      manufacturer: $('#d-manufacturer').value.trim() || null,
      maxConsumption: Number($('#d-max').value),
      userId: $('#d-user').value || null, // keep the current assignment when editing
    };
    if (id) await api('/api/devices/' + id, 'PUT', body); else await api('/api/devices', 'POST', body);
    toast(id ? 'Device updated' : 'Device created');
    clearDeviceForm();
    await loadDevices();
  }));

  $('#devices-body').addEventListener('click', run(async (e) => {
    const btn = e.target.closest('button');
    if (!btn) return;
    const id = btn.dataset.id;
    if (btn.dataset.action === 'edit-device') {
      const d = state.devices.find((x) => x.id === id);
      $('#d-id').value = d.id;
      $('#d-user').value = d.userId || '';
      $('#d-name').value = d.name;
      $('#d-description').value = d.description || '';
      $('#d-manufacturer').value = d.manufacturer || '';
      $('#d-max').value = d.maxConsumption;
      $('#device-form-title').textContent = 'Edit device';
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } else if (btn.dataset.action === 'delete-device') {
      if (!confirm('Delete this device?')) return;
      await api('/api/devices/' + id, 'DELETE');
      toast('Device deleted');
      await loadDevices();
    }
  }));

  // assign / unassign a device to a user through the dropdown
  $('#devices-body').addEventListener('change', run(async (e) => {
    const sel = e.target.closest('select[data-action="assign"]');
    if (!sel) return;
    try {
      if (sel.value) await api(`/api/devices/${sel.dataset.id}/assign/${sel.value}`, 'PUT');
      else await api(`/api/devices/${sel.dataset.id}/unassign`, 'PUT');
      toast(sel.value ? 'Device assigned' : 'Device unassigned');
    } finally {
      await loadDevices();
    }
  }));

  // ----------------------------------------------------------------------- client
  const loadMyDevices = run(async () => {
    const devices = await api('/api/devices/my');
    $('#my-devices-body').innerHTML = devices.length
      ? devices.map((d) => `
          <tr><td>${esc(d.name)}</td><td>${esc(d.description)}</td><td>${esc(d.manufacturer)}</td><td>${esc(d.maxConsumption)}</td></tr>`).join('')
      : '<tr><td colspan="4" class="empty">No devices are assigned to you yet</td></tr>';
  });

  render();
})();
