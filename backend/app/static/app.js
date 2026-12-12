const $ = (sel) => document.querySelector(sel);

function esc(text) {
  const el = document.createElement('div');
  el.textContent = text;
  return el.innerHTML;
}

function showError(message) {
  const box = $('#error');
  box.textContent = message;
  box.hidden = !message;
}

async function api(path, options = {}) {
  const res = await fetch(path, {
    headers: { 'Content-Type': 'application/json' },
    ...options,
  });
  if (!res.ok) {
    let message = `${res.status} ${res.statusText}`;
    try {
      const body = await res.json();
      message = typeof body.detail === 'string' ? body.detail : JSON.stringify(body.detail);
    } catch (_) { /* тело ошибки не в формате JSON */ }
    throw new Error(message);
  }
  return res.status === 204 ? null : res.json();
}

/* ------------------------------------------------------------ расходы */
async function loadExpenses() {
  const expenses = await api('/api/expenses');
  const list = $('#expense-list');

  const total = expenses.reduce((sum, e) => sum + e.amount, 0);
  $('#total').textContent = total.toFixed(2);

  if (!expenses.length) {
    list.innerHTML = '<li class="empty">No expenses yet.</li>';
    return;
  }
  list.innerHTML = expenses.map((e) => `
    <li data-id="${e.id}">
      <div class="grow">
        <strong>${esc(e.title)}</strong>
        <small>${esc(e.category)} · ${esc(e.spent_on)}${e.latitude != null ? ` · ${e.latitude.toFixed(3)}, ${e.longitude.toFixed(3)}` : ''}${e.receipt_url ? ` · <a href="${e.receipt_url}" target="_blank">receipt</a>` : ''}</small>
      </div>
      <span class="amount">${e.amount.toFixed(2)}</span>
      <button class="del" title="Delete" data-del-expense="${e.id}">&times;</button>
    </li>`).join('');
}

$('#expense-form').addEventListener('submit', async (ev) => {
  ev.preventDefault();
  showError('');
  const body = {
    title: $('#exp-title').value,
    amount: parseFloat($('#exp-amount').value),
    category: $('#exp-category').value,
  };
  if ($('#exp-date').value) body.spent_on = $('#exp-date').value;
  try {
    await api('/api/expenses', { method: 'POST', body: JSON.stringify(body) });
    ev.target.reset();
    $('#exp-date').value = new Date().toLocaleDateString('en-CA');
    await loadExpenses();
  } catch (err) {
    showError(`Could not save expense: ${err.message}`);
  }
});

$('#expense-list').addEventListener('click', async (ev) => {
  const id = ev.target.dataset.delExpense;
  if (!id) return;
  try {
    await api(`/api/expenses/${id}`, { method: 'DELETE' });
    await loadExpenses();
  } catch (err) {
    showError(`Could not delete expense: ${err.message}`);
  }
});

/* --------------------------------------------------------------- задачи */
async function loadTasks() {
  const tasks = await api('/api/tasks');
  const list = $('#task-list');
  if (!tasks.length) {
    list.innerHTML = '<li class="empty">No tasks yet.</li>';
    return;
  }
  list.innerHTML = tasks.map((t) => `
    <li data-id="${t.id}">
      <input type="checkbox" style="width:auto;margin:0" data-toggle-task="${t.id}" ${t.done ? 'checked' : ''}>
      <span class="grow ${t.done ? 'done' : ''}">${esc(t.title)}</span>
      <button class="del" title="Delete" data-del-task="${t.id}">&times;</button>
    </li>`).join('');
}

$('#task-form').addEventListener('submit', async (ev) => {
  ev.preventDefault();
  showError('');
  try {
    await api('/api/tasks', { method: 'POST', body: JSON.stringify({ title: $('#task-title').value }) });
    ev.target.reset();
    await loadTasks();
  } catch (err) {
    showError(`Could not add task: ${err.message}`);
  }
});

$('#task-list').addEventListener('click', async (ev) => {
  const del = ev.target.dataset.delTask;
  const toggle = ev.target.dataset.toggleTask;
  try {
    if (del) {
      await api(`/api/tasks/${del}`, { method: 'DELETE' });
      await loadTasks();
    } else if (toggle) {
      await api(`/api/tasks/${toggle}`, { method: 'PATCH', body: JSON.stringify({ done: ev.target.checked }) });
      await loadTasks();
    }
  } catch (err) {
    showError(`Task update failed: ${err.message}`);
  }
});

/* ---------------------------------------------------------------- вкладки */
document.querySelectorAll('.tab').forEach((btn) => {
  btn.addEventListener('click', () => {
    document.querySelectorAll('.tab').forEach((b) => b.classList.toggle('active', b === btn));
    $('#expenses').hidden = btn.dataset.tab !== 'expenses';
    $('#tasks').hidden = btn.dataset.tab !== 'tasks';
    showError('');
  });
});

$('#exp-date').value = new Date().toLocaleDateString('en-CA');
Promise.all([loadExpenses(), loadTasks()]).catch((err) => showError(`Failed to load data: ${err.message}`));
