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

  async function waitForCommand(path, command) {
    if (!command || !command.commandId) throw new Error('The server did not return a command ID');
    toast('Operation queued. Waiting for RabbitMQ consumer...');
    for (let attempt = 0; attempt < 40; attempt++) {
      await new Promise(resolve => setTimeout(resolve, 500));
      const status = await api(path + '/commands/' + command.commandId);
      if (status.status === 'SUCCEEDED') return status.result;
      if (status.status === 'FAILED') throw new Error(status.message || 'Operation failed');
    }
    throw new Error('Operation is still pending. Refresh the list in a moment.');
  }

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
    connectSupport();
    if (isAdmin) loadAdmin(); else { loadMyDevices(); loadHistory().catch(() => {}); }
  }

  let supportSocket = null;
  let supportRetry = null;
  function appendChat(text, cls) {
    const admin = state.user && state.user.role === 'ADMIN';
    const host = $(admin ? '#chat-messages-admin' : '#chat-messages-client');
    if (!host) return;
    const p = document.createElement('p');
    p.textContent = text; p.className = cls;
    host.appendChild(p); host.scrollTop = host.scrollHeight;
  }
  function showNotification(data) {
    const text = `⚠️ Overconsumption: device ${data.deviceId} consumed ${data.measured} kWh in the hour starting ${String(data.hourStart || '').replace('T', ' ')} (maximum ${data.maximum} kWh)`;
    ['#notifications-admin', '#notifications-client'].forEach(sel => { const el = $(sel); if (el) { const p = document.createElement('p'); p.textContent = text; el.prepend(p); } });
    toast(text, true);
  }
  function connectSupport() {
    if (!state.token || (supportSocket && (supportSocket.readyState === WebSocket.OPEN || supportSocket.readyState === WebSocket.CONNECTING))) return;
    const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:';
    supportSocket = new WebSocket(`${protocol}//${location.host}/ws?token=${encodeURIComponent(state.token)}`);
    supportSocket.addEventListener('message', (event) => {
      let data; try { data = JSON.parse(event.data); } catch { return; }
      const admin = state.user && state.user.role === 'ADMIN';
      switch (data.type) {
        case 'connected': return;
        case 'error': toast(data.message || 'Chat error', true); return;
        case 'notification': showNotification(data); return;
        case 'sent': appendChat(`You → [${data.to}]: ${data.message}`, 'chat-line chat-own'); return;
        case 'bot': {
          const label = data.source === 'ai' ? 'AI assistant' : 'EMS assistant';
          appendChat(admin ? `${label} → ${data.toName || ''} [${data.to}]: ${data.message}` : `${label}: ${data.message}`, 'chat-bot');
          return;
        }
        case 'chat':
          if (admin) {
            appendChat(`${data.fromName} [${data.from}]: ${data.message}`, 'chat-line');
            $('#chat-target-admin').value = data.from;
          } else {
            appendChat(`Administrator (${data.fromName}): ${data.message}`, 'chat-line chat-admin');
          }
          return;
        default: return;
      }
    });
    supportSocket.addEventListener('close', () => {
      supportSocket = null;
      // Reconnect automatically while logged in (e.g. after a Swarm task restart).
      if (state.token && !supportRetry) supportRetry = setTimeout(() => { supportRetry = null; connectSupport(); }, 3000);
    });
    supportSocket.addEventListener('error', () => toast('Support connection unavailable, retrying...', true));
  }
  function sendSupport(message, target) {
    if (!supportSocket || supportSocket.readyState !== WebSocket.OPEN) throw new Error('Support connection is not ready. Please try again.');
    supportSocket.send(JSON.stringify({ type: 'chat', message, to: target || '' }));
  }
  $('#chat-form-client').addEventListener('submit', (e) => { e.preventDefault(); try { const v=$('#chat-input-client').value.trim(); if(v){sendSupport(v); appendChat(`You: ${v}`, 'chat-line chat-own'); $('#chat-input-client').value='';} } catch(err){toast(err.message,true);} });
  $('#chat-form-admin').addEventListener('submit', (e) => { e.preventDefault(); try { const v=$('#chat-input-admin').value.trim(), target=$('#chat-target-admin').value.trim(); if(v&&target){sendSupport(v,target); $('#chat-input-admin').value='';} } catch(err){toast(err.message,true);} });

  function logout() {
    sessionStorage.clear();
    state.token = null;
    state.user = null;
    state.users = [];
    state.devices = [];
    if (supportRetry) { clearTimeout(supportRetry); supportRetry = null; }
    if (supportSocket) { supportSocket.close(); supportSocket = null; }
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
    const command = id ? await api('/api/users/' + id, 'PUT', body) : await api('/api/users', 'POST', body);
    await waitForCommand('/api/users', command);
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
      const command = await api('/api/users/' + id, 'DELETE');
      await waitForCommand('/api/users', command);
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
    const command = id ? await api('/api/devices/' + id, 'PUT', body) : await api('/api/devices', 'POST', body);
    await waitForCommand('/api/devices', command);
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
      const command = await api('/api/devices/' + id, 'DELETE');
      await waitForCommand('/api/devices', command);
      toast('Device deleted');
      await loadDevices();
    }
  }));

  // assign / unassign a device to a user through the dropdown
  $('#devices-body').addEventListener('change', run(async (e) => {
    const sel = e.target.closest('select[data-action="assign"]');
    if (!sel) return;
    try {
      const command = sel.value
        ? await api(`/api/devices/${sel.dataset.id}/assign/${sel.value}`, 'PUT')
        : await api(`/api/devices/${sel.dataset.id}/unassign`, 'PUT');
      await waitForCommand('/api/devices', command);
      toast(sel.value ? 'Device assigned' : 'Device unassigned');
    } finally {
      await loadDevices();
    }
  }));

  // ----------------------------------------------------------------------- client
  const loadMyDevices = run(async () => {
    const devices = await api('/api/devices/my');
    const deviceFilter = $('#history-device');
    const selectedDevice = deviceFilter.value;

    // Populate the history filter explicitly using DOM Option objects.
    // This avoids HTML-string rendering issues and preserves the selected device.
    deviceFilter.replaceChildren(new Option('All my devices', ''));
    devices.forEach((device) => {
      deviceFilter.add(new Option(device.name, String(device.id)));
    });

    if (devices.some(device => String(device.id) === selectedDevice)) {
      deviceFilter.value = selectedDevice;
    } else {
      deviceFilter.value = '';
    }

    $('#my-devices-body').innerHTML = devices.length
      ? devices.map((d) => `
          <tr><td>${esc(d.name)}</td><td>${esc(d.description)}</td><td>${esc(d.manufacturer)}</td><td>${esc(d.maxConsumption)}</td></tr>`).join('')
      : '<tr><td colspan="4" class="empty">No devices are assigned to you yet</td></tr>';
  });


  // --------------------------------------------------------- monitoring history
  function drawHistory(seriesList) {
    const host = $('#history-chart');
    const width = 960, height = 390, left = 72, right = 22, top = 28, bottom = 62;
    const plotW = width - left - right, plotH = height - top - bottom;
    const palette = ['#2563eb', '#dc2626', '#059669', '#9333ea', '#d97706', '#0891b2', '#db2777', '#4f46e5'];
    const allValues = seriesList.flatMap(s => s.points.map(p => Number(p.energyKwh || 0)));
    const maxValue = Math.max(0.1, ...allValues);
    const yMax = Math.ceil(maxValue * 1.15 * 10) / 10 || 0.1;
    const x = (hour) => left + (hour / 23) * plotW;
    const y = (value) => top + plotH - (value / yMax) * plotH;
    const ticks = 5;
    const grid = Array.from({length: ticks + 1}, (_, i) => {
      const value = yMax * i / ticks, yy = y(value);
      return `<line x1="${left}" y1="${yy}" x2="${width-right}" y2="${yy}" stroke="currentColor" opacity=".13"/>
        <text x="${left-10}" y="${yy+4}" text-anchor="end" font-size="11" fill="currentColor">${value.toFixed(2)}</text>`;
    }).join('');

    const paths = seriesList.map((series, index) => {
      const color = palette[index % palette.length];
      const values = series.points;
      const line = values.map((p, i) =>
        `${i ? 'L' : 'M'} ${x(Number(p.hourNumber))} ${y(Number(p.energyKwh || 0))}`
      ).join(' ');
      const dots = values.map(p => {
        const value = Number(p.energyKwh || 0);
        return `<circle cx="${x(Number(p.hourNumber))}" cy="${y(value)}" r="3.2" fill="${color}">
          <title>${esc(series.name)} — ${esc(p.hour)}: ${value.toFixed(3)} kWh</title>
        </circle>`;
      }).join('');
      return `<path d="${line}" fill="none" stroke="${color}" stroke-width="2.7" stroke-linecap="round" stroke-linejoin="round"/>${dots}`;
    }).join('');

    const labels = Array.from({length: 24}, (_, hour) => hour)
      .filter(hour => hour % 2 === 0)
      .map(hour => `<text x="${x(hour)}" y="${height-27}" text-anchor="middle" font-size="10" fill="currentColor">${String(hour).padStart(2, '0')}:00</text>`)
      .join('');

    const legend = seriesList.map((series, index) => {
      const color = palette[index % palette.length];
      const col = index % 3;
      const row = Math.floor(index / 3);
      const lx = left + col * 285;
      const ly = height - 5 - row * 18;
      return `<circle cx="${lx}" cy="${ly-4}" r="4" fill="${color}"/>
        <text x="${lx+10}" y="${ly}" font-size="11" fill="currentColor">${esc(series.name)}</text>`;
    }).join('');

    host.innerHTML = `<svg viewBox="0 0 ${width} ${height}" role="img" aria-label="Hourly energy consumption by device" style="width:100%;height:auto;min-height:250px" xmlns="http://www.w3.org/2000/svg">
      ${grid}
      <line x1="${left}" y1="${top}" x2="${left}" y2="${top+plotH}" stroke="currentColor" opacity=".65"/>
      <line x1="${left}" y1="${top+plotH}" x2="${width-right}" y2="${top+plotH}" stroke="currentColor" opacity=".65"/>
      ${paths}${labels}
      <text x="18" y="${top+plotH/2}" transform="rotate(-90 18 ${top+plotH/2})" text-anchor="middle" font-size="12" fill="currentColor">Energy (kWh)</text>
      <text x="${left+plotW/2}" y="${height-4}" text-anchor="middle" font-size="12" fill="currentColor">Hour of day</text>
      ${legend}
    </svg>`;
  }

  async function loadHistory() {
    const date = $('#history-date').value;
    if (!date || !state.user || state.user.role === 'ADMIN') return;

    const devices = await api('/api/devices/my');
    const selectedDeviceId = $('#history-device').value;
    const selectedDevices = selectedDeviceId
      ? devices.filter(device => String(device.id) === selectedDeviceId)
      : devices;

    if (!selectedDevices.length) {
      $('#history-chart').innerHTML = '<p class="empty">No devices are assigned to you yet.</p>';
      return;
    }

    const seriesList = await Promise.all(selectedDevices.map(async device => {
      const query = '?date=' + encodeURIComponent(date) + '&deviceId=' + encodeURIComponent(device.id);
      const points = await api('/api/monitoring/history' + query);
      return { name: device.name, points };
    }));

    drawHistory(seriesList);
  }
  // Use the browser's local date, not UTC, so the calendar matches Romania time.
  const localToday = new Date();
  $('#history-date').value = `${localToday.getFullYear()}-${String(localToday.getMonth()+1).padStart(2,'0')}-${String(localToday.getDate()).padStart(2,'0')}`;
  $('#load-history-btn').addEventListener('click', run(loadHistory));
  $('#history-date').addEventListener('change', run(loadHistory));
  $('#history-device').addEventListener('change', run(loadHistory));

  // Near-real-time refresh: changes made by an administrator appear on other open clients
  // without reloading the page. Admin lists are refreshed too, including changes from another tab.
  setInterval(async () => {
    if (!state.user) return;
    try {
      if (state.user.role === 'ADMIN') {
        await loadUsers();
        await loadDevices();
      } else {
        await loadMyDevices();
        await loadHistory();
      }
    } catch (e) { /* transient refresh failures should not interrupt the UI */ }
  }, 2500);

  render();
})();
