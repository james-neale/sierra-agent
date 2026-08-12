const state = { customers: [], customer: null, threads: [], conversation: null };

const $ = (selector) => document.querySelector(selector);
const customerSelect = $('#customer');
const threads = $('#threads');
const messages = $('#messages');
const events = $('#events');
const composer = $('#composer');
const messageInput = $('#message');
const sendButton = $('#send');
const testTimeInput = $('#test-time');
const applyTimeButton = $('#apply-time');
const clearTimeButton = $('#clear-time');
const personaModal = $('#persona-modal');
const personaForm = $('#persona-form');
const openPersonaButton = $('#open-persona');
const personaPreset = $('#persona-preset');
const personaName = $('#persona-name');
const personaInstructions = $('#persona-instructions');
const personaMaxLength = $('#persona-max-length');
const personaClosingPolicy = $('#persona-closing-policy');
const personaQualityEnabled = $('#persona-quality-enabled');
const behaviorModal = $('#behavior-modal');
const behaviorForm = $('#behavior-form');
const openBehaviorButton = $('#open-behavior');
const behaviorName = $('#behavior-name');
const behaviorInstructions = $('#behavior-instructions');

const PERSONAS = {
  'trail-guide': {
    name: 'Sierra Trail Guide',
    instructions: 'Be warm, concise, and enthusiastic. Use an occasional outdoors reference or mountain emoji without forcing one into every response.',
    maxResponseCharacters: 600, closingQuestionPolicy: 'OPTIONAL', responseQualityChecksEnabled: true
  },
  'calm-support': {
    name: 'Calm Support Specialist',
    instructions: 'Be reassuring, patient, and direct. Acknowledge frustration briefly, then give the clearest next step without unnecessary flourish.',
    maxResponseCharacters: 500, closingQuestionPolicy: 'OPTIONAL', responseQualityChecksEnabled: true
  },
  'gear-expert': {
    name: 'Practical Gear Expert',
    instructions: 'Be knowledgeable and pragmatic. Explain recommendations through concrete use cases, trade-offs, and relevant product facts.',
    maxResponseCharacters: 700, closingQuestionPolicy: 'FORBIDDEN', responseQualityChecksEnabled: true
  }
};

async function request(path, options = {}) {
  const response = await fetch(path, {
    ...options,
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) }
  });
  const body = await response.json();
  if (!response.ok) throw new Error(body.error || `Request failed (${response.status})`);
  return body;
}

function showError(error) {
  const previous = $('.error');
  if (previous) previous.remove();
  const banner = document.createElement('div');
  banner.className = 'error';
  banner.textContent = error.message;
  $('.chat-panel').insertBefore(banner, composer);
}

async function loadCustomers() {
  state.customers = await request('/api/customers');
  customerSelect.innerHTML = state.customers.map(customer =>
    `<option value="${escapeHtml(customer.email)}">${escapeHtml(customer.name)}</option>`
  ).join('');
  state.customer = state.customers[0];
  await loadThreads();
}

async function loadThreads() {
  state.threads = await request(`/api/conversations?customerEmail=${encodeURIComponent(state.customer.email)}`);
  renderThreads();
  if (state.threads.length) await openThread(state.threads[0].conversationId);
  else resetConversation();
}

function renderThreads() {
  threads.innerHTML = state.threads.length ? state.threads.map(thread => {
    const active = state.conversation?.conversationId === thread.conversationId ? ' active' : '';
    return `<button class="thread${active}" data-id="${thread.conversationId}" type="button">
      <strong>${thread.conversationId.slice(0, 13)}…</strong>
      <span>${thread.messageCount} messages · ${formatDate(thread.startedAt)}${thread.escalation ? ' · escalated' : ''}</span>
    </button>`;
  }).join('') : '<p class="helper">No trails yet. Start the first conversation.</p>';
  document.querySelectorAll('.thread').forEach(button =>
    button.addEventListener('click', () => openThread(button.dataset.id)));
}

async function createThread() {
  state.conversation = await request('/api/conversations', {
    method: 'POST', body: JSON.stringify({ customerEmail: state.customer.email })
  });
  await loadThreads();
}

async function openThread(id) {
  state.conversation = await request(
    `/api/conversations/${id}?customerEmail=${encodeURIComponent(state.customer.email)}`);
  renderConversation();
  renderThreads();
}

function resetConversation() {
  state.conversation = null;
  $('#thread-title').textContent = 'Start a conversation';
  messages.innerHTML = `<div class="empty-state"><div class="contour" aria-hidden="true"></div>
    <h3>Ready for the next question</h3><p>Ask about an order, browse the full order list, or get product recommendations.</p></div>`;
  events.innerHTML = '<p class="helper">Tool calls and results will appear here after the agent takes action.</p>';
  renderComposerState();
  renderClock();
  renderPersona();
  renderBehavior();
}

function renderConversation() {
  const conversation = state.conversation;
  $('#thread-title').textContent = `${conversation.customer.name} · ${conversation.conversationId.slice(0, 8)}`;
  let assistantMessageNumber = 0;
  messages.innerHTML = conversation.messages.length ? conversation.messages.map(item => {
    if (item.role === 'assistant') assistantMessageNumber += 1;
    const attachments = item.role === 'assistant'
      ? conversation.orderAttachments.filter(value => value.assistantMessageNumber === assistantMessageNumber)
      : [];
    return `<article class="message ${item.role}">
      <div class="role">${item.role === 'user' ? 'Customer' : 'Sierra'}</div>
      <div class="bubble">${escapeHtml(item.content)}</div>
      ${attachments.map(renderOrderAttachment).join('')}
    </article>`;
  }).join('') : `<div class="empty-state"><div class="contour" aria-hidden="true"></div>
      <h3>A fresh trail</h3><p>Try “Can you list my orders?” or “Show me winter adventure gear.”</p></div>`;
  messages.scrollTop = messages.scrollHeight;

  const clockEvent = conversation.currentTimeOverride ? `
    <article class="event-card">
      <strong>current_time_overridden · active</strong>
      <code>Pacific: ${escapeHtml(conversation.pacificTimeOverride)}\nUTC: ${escapeHtml(conversation.currentTimeOverride)}</code>
    </article>` : '';
  const personaEvent = `
    <article class="event-card">
      <strong>conversation_persona_set · active</strong>
      <code>${escapeHtml(conversation.persona.name)}\n${escapeHtml(conversation.persona.instructions)}\nmax: ${conversation.persona.maxResponseCharacters} chars\nclosing question: ${escapeHtml(conversation.persona.closingQuestionPolicy)}\nquality checks: ${conversation.persona.responseQualityChecksEnabled ? 'enabled' : 'disabled'}</code>
    </article>`;
  const behaviorEvent = `
    <article class="event-card">
      <strong>conversation_agent_behavior_set · active</strong>
      <code>${escapeHtml(conversation.agentBehavior.name)}\n${escapeHtml(conversation.agentBehavior.instructions)}</code>
    </article>`;
  const toolEvents = conversation.toolCalls.map(call => `
    <article class="event-card ${call.output !== null ? '' : 'pending'}">
      <strong>${escapeHtml(call.name)} · ${call.output !== null ? 'completed' : 'pending'}</strong>
      <code>call_id: ${escapeHtml(call.callId)}\narguments: ${escapeHtml(pretty(call.arguments))}${call.output ? `\nresult: ${escapeHtml(pretty(call.output))}` : ''}</code>
    </article>`).join('');
  const adversaryEvents = conversation.adversaryChecks.map(check => `
    <article class="event-card ${check.passed ? '' : 'failed'}">
      <strong>adversary_check_completed · ${check.passed ? 'passed' : 'blocked'}</strong>
      <code>customer message: ${check.customerMessageNumber}${check.reasons.length ? `\nreasons: ${escapeHtml(check.reasons.join(', '))}` : ''}</code>
    </article>`).join('');
  const qualityEvents = conversation.qualityChecks.map(check => `
    <article class="event-card ${check.passed ? '' : 'failed'}">
      <strong>response_quality_checked · ${check.enabled ? (check.passed ? 'passed' : 'advisory finding') : 'disabled'}</strong>
      <code>assistant message: ${check.assistantMessageNumber}${check.violations.length ? `\n${escapeHtml(check.violations.join('\n'))}` : ''}</code>
    </article>`).join('');
  const attachmentEvents = conversation.orderAttachments.map(attachment => `
    <article class="event-card">
      <strong>order_attachment_produced · message ${attachment.assistantMessageNumber}</strong>
      <code>${escapeHtml(attachment.orderNumber)}\nstatus: ${escapeHtml(attachment.status)}\nsource call: ${escapeHtml(attachment.callId)}</code>
    </article>`).join('');
  const escalationEvent = conversation.escalation ? `
    <article class="event-card failed">
      <strong>conversation_escalated · terminal failure</strong>
      <code>reason: ${escapeHtml(conversation.escalation.reason)}\nsource call: ${escapeHtml(conversation.escalation.callId)}\nat: ${escapeHtml(conversation.escalation.escalatedAt)}</code>
    </article>` : '';
  events.innerHTML = behaviorEvent + personaEvent + clockEvent + toolEvents + attachmentEvents + adversaryEvents + qualityEvents + escalationEvent;
  renderComposerState();
  renderClock();
  renderPersona();
  renderBehavior();
}

function renderComposerState() {
  const escalated = Boolean(state.conversation?.escalation);
  composer.classList.toggle('terminal', escalated);
  messageInput.disabled = escalated;
  sendButton.disabled = escalated;
  messageInput.placeholder = escalated
    ? 'This conversation has been handed to human support.'
    : 'Ask Sierra about an order or product…';
}

function renderPersona() {
  const active = Boolean(state.conversation);
  openPersonaButton.disabled = !active;
  if (!active) {
    $('#active-persona-name').textContent = 'No conversation selected';
    $('#persona-status').textContent = 'Start a conversation to configure its persona.';
    return;
  }
  const persona = state.conversation.persona;
  $('#active-persona-name').textContent = persona.name;
  $('#persona-status').textContent = `${persona.maxResponseCharacters} chars · closing question ${persona.closingQuestionPolicy.toLowerCase()} · quality checks ${persona.responseQualityChecksEnabled ? 'on' : 'off'}`;
}

function populatePersonaModal() {
  const persona = state.conversation.persona;
  const preset = Object.entries(PERSONAS).find(([, value]) =>
    value.name === persona.name && value.instructions === persona.instructions &&
    value.maxResponseCharacters === persona.maxResponseCharacters &&
    value.closingQuestionPolicy === persona.closingQuestionPolicy)?.[0] || 'custom';
  personaPreset.value = preset;
  personaName.value = persona.name;
  personaInstructions.value = persona.instructions;
  personaMaxLength.value = persona.maxResponseCharacters;
  personaClosingPolicy.value = persona.closingQuestionPolicy;
  personaQualityEnabled.checked = persona.responseQualityChecksEnabled;
}

function renderBehavior() {
  const active = Boolean(state.conversation);
  openBehaviorButton.disabled = !active;
  if (!active) {
    $('#active-behavior-name').textContent = 'No conversation selected';
    $('#behavior-status').textContent = 'Start a conversation to inspect its operational instructions.';
    return;
  }
  $('#active-behavior-name').textContent = state.conversation.agentBehavior.name;
  $('#behavior-status').textContent = 'Controls tools, factuality, privacy, and escalation policy for this conversation.';
}

function populateBehaviorModal() {
  behaviorName.value = state.conversation.agentBehavior.name;
  behaviorInstructions.value = state.conversation.agentBehavior.instructions;
}

async function updateBehavior() {
  if (!state.conversation) return;
  state.conversation = await request(
    `/api/conversations/${state.conversation.conversationId}/behavior`, {
      method: 'PUT',
      body: JSON.stringify({
        customerEmail: state.customer.email,
        name: behaviorName.value,
        instructions: behaviorInstructions.value
      })
    });
  renderConversation();
  behaviorModal.close();
}

async function updatePersona() {
  if (!state.conversation) return;
  state.conversation = await request(
    `/api/conversations/${state.conversation.conversationId}/persona`, {
      method: 'PUT',
      body: JSON.stringify({
        customerEmail: state.customer.email,
        name: personaName.value,
        instructions: personaInstructions.value,
        maxResponseCharacters: Number(personaMaxLength.value),
        closingQuestionPolicy: personaClosingPolicy.value,
        responseQualityChecksEnabled: personaQualityEnabled.checked
      })
    });
  renderConversation();
  personaModal.close();
}

function renderOrderAttachment(attachment) {
  const tracking = attachment.trackingUrl ? `<a href="${escapeHtml(attachment.trackingUrl)}" target="_blank" rel="noopener">Track with USPS ↗</a>` : '';
  const productNames = attachment.productNames.length ? attachment.productNames : attachment.productSkus;
  const items = productNames.length ? `<span>Items: ${escapeHtml(productNames.join(', '))}</span>` : '';
  return `<section class="order-attachment" aria-label="Order ${escapeHtml(attachment.orderNumber)} status">
    <div><span class="attachment-label">Order</span><strong>${escapeHtml(attachment.orderNumber)}</strong></div>
    <div><span class="attachment-label">Status</span><strong>${escapeHtml(formatStatus(attachment.status))}</strong></div>
    ${items}${tracking}
  </section>`;
}

function renderClock() {
  const active = Boolean(state.conversation);
  testTimeInput.disabled = !active;
  applyTimeButton.disabled = !active;
  clearTimeButton.disabled = !active || !state.conversation?.currentTimeOverride;
  testTimeInput.value = state.conversation?.pacificTimeOverride?.slice(0, 16) || '';
  $('#clock-status').textContent = state.conversation?.currentTimeOverride
    ? `Override active for this conversation (${state.conversation.pacificTimeOverride} Pacific).`
    : 'Using the real current time.';
}

async function updateTimeOverride(pacificLocalTime) {
  if (!state.conversation) return;
  state.conversation = await request(
    `/api/conversations/${state.conversation.conversationId}/time`, {
      method: 'PUT',
      body: JSON.stringify({ customerEmail: state.customer.email, pacificLocalTime })
    });
  renderConversation();
}

composer.addEventListener('submit', async event => {
  event.preventDefault();
  const content = messageInput.value.trim();
  if (!content) return;
  try {
    if (!state.conversation) await createThread();
    sendButton.disabled = true;
    sendButton.textContent = 'Hiking…';
    messageInput.value = '';
    state.conversation = await request(
      `/api/conversations/${state.conversation.conversationId}/messages`, {
        method: 'POST',
        body: JSON.stringify({ customerEmail: state.customer.email, content })
      });
    renderConversation();
    await loadThreadListOnly();
  } catch (error) { showError(error); }
  finally {
    sendButton.innerHTML = 'Send <span aria-hidden="true">↗</span>';
    renderComposerState();
  }
});

async function loadThreadListOnly() {
  state.threads = await request(`/api/conversations?customerEmail=${encodeURIComponent(state.customer.email)}`);
  renderThreads();
}

customerSelect.addEventListener('change', async () => {
  state.customer = state.customers.find(customer => customer.email === customerSelect.value);
  state.conversation = null;
  try { await loadThreads(); } catch (error) { showError(error); }
});
$('#new-thread').addEventListener('click', () => createThread().catch(showError));
applyTimeButton.addEventListener('click', () => {
  if (!testTimeInput.value) {
    showError(new Error('Choose a Pacific date and time first.'));
    return;
  }
  updateTimeOverride(testTimeInput.value).catch(showError);
});
clearTimeButton.addEventListener('click', () => updateTimeOverride('').catch(showError));
personaPreset.addEventListener('change', () => {
  const selected = PERSONAS[personaPreset.value];
  if (selected) {
    personaName.value = selected.name;
    personaInstructions.value = selected.instructions;
    personaMaxLength.value = selected.maxResponseCharacters;
    personaClosingPolicy.value = selected.closingQuestionPolicy;
    personaQualityEnabled.checked = selected.responseQualityChecksEnabled;
  }
});
openPersonaButton.addEventListener('click', () => {
  if (!state.conversation) return;
  populatePersonaModal();
  personaModal.showModal();
});
personaForm.addEventListener('submit', event => {
  event.preventDefault();
  updatePersona().catch(showError);
});
$('#cancel-persona').addEventListener('click', () => personaModal.close());
openBehaviorButton.addEventListener('click', () => {
  if (!state.conversation) return;
  populateBehaviorModal();
  behaviorModal.showModal();
});
behaviorForm.addEventListener('submit', event => {
  event.preventDefault();
  updateBehavior().catch(showError);
});
$('#cancel-behavior').addEventListener('click', () => behaviorModal.close());
$('#toggle-events').addEventListener('click', event => {
  const panel = $('#event-panel');
  panel.classList.toggle('hidden');
  const hidden = panel.classList.contains('hidden');
  event.currentTarget.textContent = hidden ? 'Show event trail' : 'Hide event trail';
  event.currentTarget.setAttribute('aria-expanded', String(!hidden));
});
messageInput.addEventListener('keydown', event => {
  if (event.key === 'Enter' && !event.shiftKey) { event.preventDefault(); composer.requestSubmit(); }
});
messageInput.addEventListener('input', () => {
  messageInput.style.height = 'auto';
  messageInput.style.height = `${messageInput.scrollHeight}px`;
});

function pretty(value) { try { return JSON.stringify(JSON.parse(value), null, 2); } catch { return value; } }
function formatStatus(value) { return String(value).replaceAll('-', ' ').replace(/\b\w/g, letter => letter.toUpperCase()); }
function formatDate(value) { return new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' }).format(new Date(value)); }
function escapeHtml(value) { const node = document.createElement('div'); node.textContent = String(value); return node.innerHTML; }

loadCustomers().catch(showError);
