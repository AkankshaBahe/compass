const chat = document.getElementById('chat');
const composer = document.getElementById('composer');
const input = document.getElementById('message');
const send = document.getElementById('send');
const examples = document.getElementById('examples');
const engine = document.getElementById('engine');

const conversationId = (() => {
  const existing = localStorage.getItem('compass.conversation');
  if (existing) return existing;
  const created = `c-${Math.random().toString(36).slice(2, 10)}`;
  localStorage.setItem('compass.conversation', created);
  return created;
})();

function addUserMessage(text) {
  const wrapper = document.createElement('div');
  wrapper.className = 'msg user';
  const bubble = document.createElement('div');
  bubble.className = 'bubble';
  bubble.textContent = text;
  wrapper.appendChild(bubble);
  chat.appendChild(wrapper);
  chat.scrollTop = chat.scrollHeight;
}

function addAnswer(body) {
  const wrapper = document.createElement('div');
  wrapper.className = 'msg bot';
  const bubble = document.createElement('div');
  bubble.className = 'bubble';
  bubble.textContent = body.reply;
  wrapper.appendChild(bubble);

  const meta = document.createElement('div');
  meta.className = 'meta';
  for (const call of body.toolCalls) {
    const chip = document.createElement('span');
    chip.className = 'chip tool';
    chip.textContent = `tool: ${call.tool}(${call.arguments})`;
    meta.appendChild(chip);
  }
  if (body.sources.length) {
    const chip = document.createElement('span');
    chip.className = 'chip';
    chip.textContent = `${body.sources.length} passages retrieved`;
    meta.appendChild(chip);
  }
  wrapper.appendChild(meta);

  if (body.sources.length) {
    const list = document.createElement('div');
    list.className = 'sources';
    for (const source of body.sources) {
      const item = document.createElement('div');
      item.className = 'source';
      const label = document.createElement('b');
      label.textContent = `[${source.number}] ${source.title} · ${source.score}`;
      const snippet = document.createElement('span');
      snippet.className = 'snippet';
      const flat = source.snippet.replace(/\s+/g, ' ');
      snippet.textContent = flat.slice(0, 220) + (flat.length > 220 ? '…' : '');
      item.append(label, snippet);
      list.appendChild(item);
    }
    wrapper.appendChild(list);
  }

  chat.appendChild(wrapper);
  chat.scrollTop = chat.scrollHeight;
}

async function ask(text) {
  addUserMessage(text);
  send.disabled = true;
  try {
    const response = await fetch('/api/chat', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ conversationId, message: text }),
    });
    if (!response.ok) {
      const problem = await response.json().catch(() => ({}));
      addAnswer({ reply: problem.detail || 'Something went wrong.', sources: [], toolCalls: [] });
      return;
    }
    addAnswer(await response.json());
  } finally {
    send.disabled = false;
  }
}

composer.addEventListener('submit', async (event) => {
  event.preventDefault();
  const text = input.value.trim();
  if (!text) return;
  input.value = '';
  await ask(text);
});

(async function start() {
  try {
    const response = await fetch('/api/examples');
    const items = await response.json();
    for (const item of items) {
      const button = document.createElement('button');
      button.type = 'button';
      button.textContent = item;
      button.addEventListener('click', () => ask(item));
      examples.appendChild(button);
    }
  } catch { /* examples are a convenience */ }

  try {
    const response = await fetch('/api/health');
    const body = await response.json();
    engine.textContent = `engine: ${body.engine}`;
  } catch {
    engine.textContent = 'engine: unreachable';
  }
})();
