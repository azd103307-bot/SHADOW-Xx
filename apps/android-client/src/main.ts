import './style.css';

type Model = { id: string; name?: string; owned_by?: string };
type ChatMessage = { role: 'user' | 'assistant'; content: string };

const root = document.querySelector<HTMLDivElement>('#app')!;
const savedServer = localStorage.getItem('shadow-ai-server') ?? 'http://10.0.2.2:3001';
let server = savedServer.replace(/\/$/, '');
let apiKey = '';
let models: Model[] = [];
let selectedModel = 'auto';
let messages: ChatMessage[] = [];
let busy = false;

root.innerHTML = `
  <main class="shell">
    <header class="topbar">
      <div class="brand-mark">✦</div>
      <div><strong>SHADOW AI</strong><small>بوابتك إلى نماذج الذكاء الاصطناعي</small></div>
      <span class="status" id="status">غير متصل</span>
    </header>

    <section class="panel settings" id="settings">
      <div class="section-title"><div><span class="eyebrow">الاتصال</span><h1>إعداد الخادم</h1></div><span class="step">01</span></div>
      <label>عنوان الخادم</label>
      <input id="server" dir="ltr" inputmode="url" placeholder="https://your-server.example.com" />
      <label>مفتاح البوابة الموحد</label>
      <input id="key" dir="ltr" type="password" autocomplete="off" placeholder="freellmapi-..." />
      <p class="hint">أدخل عنوان خادم FreeAIGateway ومفتاحه الموحد. لا تضع مفاتيح مزودي الخدمة هنا.</p>
      <button id="connect" class="primary">اتصال وتحميل النماذج</button>
      <p id="connect-error" class="error" role="alert"></p>
    </section>

    <section class="panel chat-panel">
      <div class="section-title"><div><span class="eyebrow">المساعد</span><h2>محادثة جديدة</h2></div><span class="live-dot"></span></div>
      <div class="model-row">
        <label for="model">النموذج</label>
        <select id="model" disabled><option value="auto">Auto — اختيار تلقائي</option></select>
      </div>
      <div id="messages" class="messages">
        <div class="welcome"><div class="welcome-icon">✧</div><h3>ابدأ محادثتك</h3><p>اتصل بخادمك أولاً، ثم اكتب سؤالك في الأسفل.</p></div>
      </div>
      <form id="composer" class="composer">
        <textarea id="prompt" rows="1" placeholder="اكتب رسالتك هنا..." disabled></textarea>
        <button id="send" type="submit" aria-label="إرسال" disabled>➤</button>
      </form>
      <div class="footnote">تُرسل الرسائل إلى خادمك المتصل. لا تشارك مفتاح البوابة مع الآخرين.</div>
    </section>
  </main>
`;

const $ = <T extends HTMLElement>(id: string) => document.getElementById(id) as T;
const statusEl = $('status');
const serverInput = $('server') as HTMLInputElement;
const keyInput = $('key') as HTMLInputElement;
const modelSelect = $('model') as HTMLSelectElement;
const connectButton = $('connect') as HTMLButtonElement;
const connectError = $('connect-error');
const messagesEl = $('messages');
const promptInput = $('prompt') as HTMLTextAreaElement;
const sendButton = $('send') as HTMLButtonElement;

serverInput.value = server;

function setConnected(connected: boolean) {
  statusEl.textContent = connected ? 'متصل' : 'غير متصل';
  statusEl.classList.toggle('connected', connected);
  modelSelect.disabled = !connected;
  promptInput.disabled = !connected;
  sendButton.disabled = !connected || busy;
  connectButton.textContent = connected ? 'إعادة تحميل النماذج' : 'اتصال وتحميل النماذج';
}

function renderMessages() {
  messagesEl.innerHTML = '';
  if (!messages.length) {
    messagesEl.innerHTML = '<div class="welcome"><div class="welcome-icon">✧</div><h3>ابدأ محادثتك</h3><p>اكتب رسالتك في الأسفل لبدء الحوار.</p></div>';
    return;
  }
  for (const message of messages) {
    const item = document.createElement('article');
    item.className = `bubble ${message.role}`;
    const label = document.createElement('span');
    label.className = 'bubble-label';
    label.textContent = message.role === 'user' ? 'أنت' : 'SHADOW AI';
    const body = document.createElement('p');
    body.textContent = message.content;
    item.append(label, body);
    messagesEl.append(item);
  }
  messagesEl.scrollTop = messagesEl.scrollHeight;
}

function getError(data: any, fallback: string) {
  return data?.error?.message || data?.message || fallback;
}

connectButton.addEventListener('click', async () => {
  const enteredServer = serverInput.value.trim().replace(/\/$/, '');
  const enteredKey = keyInput.value.trim();
  connectError.textContent = '';
  if (!/^https?:\/\//i.test(enteredServer)) {
    connectError.textContent = 'أدخل عنواناً صحيحاً يبدأ بـ http:// أو https://';
    return;
  }
  if (!enteredKey) {
    connectError.textContent = 'أدخل مفتاح البوابة الموحد.';
    return;
  }
  connectButton.disabled = true;
  connectButton.textContent = 'جارٍ الاتصال...';
  try {
    const response = await fetch(`${enteredServer}/v1/models`, {
      headers: { Authorization: `Bearer ${enteredKey}` }
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(getError(data, `فشل الاتصال: HTTP ${response.status}`));
    const list = Array.isArray(data.data) ? data.data as Model[] : [];
    if (!list.length) throw new Error('اتصل الخادم لكنه لم يُرجع قائمة نماذج.');
    server = enteredServer;
    apiKey = enteredKey;
    models = list;
    localStorage.setItem('shadow-ai-server', server);
    modelSelect.innerHTML = '';
    for (const model of models) {
      const option = document.createElement('option');
      option.value = model.id;
      option.textContent = model.id === 'auto' ? 'Auto — اختيار تلقائي' : (model.name || model.id);
      modelSelect.append(option);
    }
    selectedModel = models.some(m => m.id === 'auto') ? 'auto' : models[0].id;
    modelSelect.value = selectedModel;
    setConnected(true);
    keyInput.value = '';
    renderMessages();
  } catch (error) {
    apiKey = '';
    setConnected(false);
    connectError.textContent = error instanceof Error ? error.message : 'تعذر الاتصال بالخادم.';
  } finally {
    connectButton.disabled = false;
    if (!apiKey) connectButton.textContent = 'اتصال وتحميل النماذج';
  }
});

modelSelect.addEventListener('change', () => { selectedModel = modelSelect.value; });

$('composer').addEventListener('submit', async (event) => {
  event.preventDefault();
  const content = promptInput.value.trim();
  if (!content || !apiKey || busy) return;
  messages.push({ role: 'user', content });
  promptInput.value = '';
  busy = true;
  sendButton.disabled = true;
  const pending: ChatMessage = { role: 'assistant', content: 'جارٍ التفكير...' };
  messages.push(pending);
  renderMessages();
  try {
    const response = await fetch(`${server}/v1/chat/completions`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${apiKey}`
      },
      body: JSON.stringify({
        model: selectedModel,
        messages: messages.slice(0, -1).map(m => ({ role: m.role, content: m.content })),
        stream: false
      })
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(getError(data, `فشل الطلب: HTTP ${response.status}`));
    const answer = data?.choices?.[0]?.message?.content;
    if (typeof answer !== 'string' || !answer.trim()) throw new Error('لم يُرجع النموذج نصاً.');
    pending.content = answer;
  } catch (error) {
    pending.content = `تعذر إكمال الطلب: ${error instanceof Error ? error.message : 'خطأ غير معروف'}`;
  } finally {
    busy = false;
    setConnected(Boolean(apiKey));
    renderMessages();
  }
});

renderMessages();
setConnected(false);