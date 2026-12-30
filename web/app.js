const STORAGE_KEY = "assistant-ia-state-v1";
const emptyState = () => ({ chats: [], activeId: null, settings: { url: "", model: "", key: "" } });
const createId = () => globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(36).slice(2)}`;

function readState() {
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY));
    if (!saved || !Array.isArray(saved.chats)) return emptyState();
    return {
      chats: saved.chats,
      activeId: saved.activeId || null,
      settings: { ...emptyState().settings, ...saved.settings }
    };
  } catch (error) {
    if (!(error instanceof SyntaxError)) throw error;
    console.warn("L'historique local est illisible; il ne sera pas chargé.", error);
    return emptyState();
  }
}

let state = readState();
let busy = false;
let recognition = null;
let nativeListening = false;
const $ = (selector) => document.querySelector(selector);
const chatPage = $("#chat-page");
const settingsPage = $("#settings-page");
const welcome = $("#welcome");
const messages = $("#messages");
const input = $("#message-input");
const sendButton = $("#send-button");
const voiceStatus = $("#voice-status");

function persist() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
}

function activeChat() {
  return state.chats.find((chat) => chat.id === state.activeId) || null;
}

function renderHistory() {
  const list = $("#history-list");
  list.replaceChildren();
  [...state.chats].reverse().forEach((chat) => {
    const button = document.createElement("button");
    button.type = "button";
    button.className = `history-item${chat.id === state.activeId ? " selected" : ""}`;
    button.textContent = chat.title || "Nouvelle discussion";
    button.title = button.textContent;
    button.addEventListener("click", () => {
      setMenuOpen(false);
      state.activeId = chat.id;
      persist();
      showPage("chat");
      render();
    });
    list.append(button);
  });
}

function appendMessage(role, text, pending = false) {
  const row = document.createElement("article");
  row.className = `message ${role}${pending ? " pending" : ""}`;
  const avatar = document.createElement("span");
  avatar.className = "message-avatar";
  avatar.textContent = role === "assistant" ? "✦" : "●";
  const body = document.createElement("div");
  body.className = "message-body";
  const label = document.createElement("p");
  label.className = "message-role";
  label.textContent = role === "assistant" ? "Assistant" : "Vous";
  const content = document.createElement("p");
  content.className = "message-text";
  content.textContent = text;
  body.append(label, content);
  row.append(avatar, body);
  messages.append(row);
  messages.scrollTop = messages.scrollHeight;
  return content;
}

function render() {
  const chat = activeChat();
  messages.replaceChildren();
  const hasMessages = Boolean(chat?.messages.length);
  welcome.hidden = hasMessages;
  messages.classList.toggle("has-messages", hasMessages);
  chat?.messages.forEach(({ role, content }) => appendMessage(role, content));
  renderHistory();
}

function showPage(page) {
  const isChat = page === "chat";
  chatPage.hidden = !isChat;
  settingsPage.hidden = isChat;
  document.querySelectorAll(".nav-link").forEach((button) => {
    button.classList.toggle("active", button.dataset.page === page);
  });
  if (!isChat) fillSettings();
}

function setMenuOpen(open) {
  document.body.classList.toggle("menu-open", open);
  $("#mobile-menu").setAttribute("aria-expanded", String(open));
  $("#nav-overlay").hidden = !open;
}

function fillSettings() {
  $("#api-url").value = state.settings.url;
  $("#model-name").value = state.settings.model;
  $("#api-key").value = state.settings.key;
}

function newChat() {
  const chat = { id: createId(), title: "Nouvelle discussion", messages: [] };
  state.chats.push(chat);
  state.activeId = chat.id;
  persist();
  setMenuOpen(false);
  showPage("chat");
  render();
  input.focus();
}

function getOrCreateChat() {
  let chat = activeChat();
  if (!chat) {
    chat = { id: createId(), title: "Nouvelle discussion", messages: [] };
    state.chats.push(chat);
    state.activeId = chat.id;
  }
  return chat;
}

async function sendMessage(text) {
  const content = text.trim();
  if (!content || busy) return;
  if (!state.settings.url) {
    voiceStatus.textContent = "Configurez d'abord l'URL de l'API dans Paramètres.";
    showPage("settings");
    return;
  }

  const chat = getOrCreateChat();
  chat.messages.push({ role: "user", content });
  if (chat.messages.filter((message) => message.role === "user").length === 1) {
    chat.title = content.slice(0, 42) + (content.length > 42 ? "…" : "");
  }
  input.value = "";
  input.style.height = "auto";
  voiceStatus.textContent = "";
  persist();
  render();

  busy = true;
  sendButton.disabled = true;
  const pendingText = appendMessage("assistant", "Réflexion en cours…", true);
  const payload = { messages: chat.messages.map(({ role, content: message }) => ({ role, content: message })) };
  if (state.settings.model) payload.model = state.settings.model;
  const headers = { "Content-Type": "application/json" };
  if (state.settings.key) headers.Authorization = `Bearer ${state.settings.key}`;

  try {
    const response = await fetch(state.settings.url, {
      method: "POST",
      headers,
      body: JSON.stringify(payload)
    });
    if (!response.ok) {
      const details = (await response.text()).slice(0, 300);
      throw new Error(`Erreur API (${response.status})${details ? ` : ${details}` : ""}`);
    }
    const data = await response.json();
    const answer = data.choices?.[0]?.message?.content ?? data.message?.content;
    if (typeof answer !== "string" || !answer.trim()) throw new Error("La réponse de l'API ne contient pas de texte.");
    chat.messages.push({ role: "assistant", content: answer.trim() });
    persist();
    render();
  } catch (error) {
    pendingText.textContent = `${error.message}. Vérifiez l'URL, le modèle et le CORS de votre serveur.`;
    pendingText.closest(".message").classList.remove("pending");
  } finally {
    busy = false;
    sendButton.disabled = false;
    input.focus();
  }
}

$("#chat-form").addEventListener("submit", (event) => {
  event.preventDefault();
  sendMessage(input.value);
});
input.addEventListener("input", () => {
  input.style.height = "auto";
  input.style.height = `${Math.min(input.scrollHeight, 150)}px`;
});
input.addEventListener("keydown", (event) => {
  if (event.key === "Enter" && !event.shiftKey) {
    event.preventDefault();
    $("#chat-form").requestSubmit();
  }
});
$("#new-chat").addEventListener("click", newChat);
$("#clear-history").addEventListener("click", () => {
  if (!state.chats.length || !window.confirm("Effacer toutes les discussions enregistrées dans ce navigateur ?")) return;
  state.chats = [];
  state.activeId = null;
  persist();
  render();
});
document.querySelectorAll(".nav-link").forEach((button) => {
  button.addEventListener("click", () => {
    setMenuOpen(false);
    showPage(button.dataset.page);
  });
});
$("#mobile-menu").addEventListener("click", () => {
  setMenuOpen(!document.body.classList.contains("menu-open"));
});
$("#nav-overlay").addEventListener("click", () => setMenuOpen(false));
document.addEventListener("keydown", (event) => {
  if (event.key === "Escape") setMenuOpen(false);
});
document.querySelectorAll(".suggestion").forEach((button) => {
  button.addEventListener("click", () => {
    input.value = button.dataset.prompt;
    sendMessage(input.value);
  });
});
$("#settings-form").addEventListener("submit", (event) => {
  event.preventDefault();
  const url = $("#api-url").value.trim();
  try {
    const parsed = new URL(url);
    if (!["http:", "https:"].includes(parsed.protocol)) throw new Error();
  } catch {
    $("#settings-status").textContent = "Saisissez une URL HTTP ou HTTPS valide.";
    return;
  }
  state.settings = {
    url,
    model: $("#model-name").value.trim(),
    key: $("#api-key").value
  };
  persist();
  $("#settings-status").textContent = "Paramètres enregistrés sur cet appareil.";
  window.setTimeout(() => { $("#settings-status").textContent = ""; }, 3500);
});

const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
window.assistantNativeSpeechStatus = (message) => {
  voiceStatus.textContent = message;
};
window.assistantNativeSpeechResult = (text) => {
  nativeListening = false;
  $("#microphone").classList.remove("listening");
  input.value = text;
  input.dispatchEvent(new Event("input"));
  voiceStatus.textContent = "Texte dicté. Appuyez sur Envoyer pour continuer.";
  input.focus();
};
window.assistantNativeSpeechError = (message) => {
  nativeListening = false;
  $("#microphone").classList.remove("listening");
  voiceStatus.textContent = message;
};
$("#microphone").addEventListener("click", () => {
  if (window.AndroidVoiceBridge) {
    if (nativeListening) {
      window.AndroidVoiceBridge.stopListening();
      return;
    }
    nativeListening = true;
    $("#microphone").classList.add("listening");
    voiceStatus.textContent = "Préparation du microphone…";
    window.AndroidVoiceBridge.startListening();
    return;
  }
  if (!SpeechRecognition) {
    voiceStatus.textContent = "La dictée vocale n'est pas prise en charge par ce navigateur.";
    return;
  }
  if (recognition) {
    recognition.stop();
    return;
  }
  recognition = new SpeechRecognition();
  recognition.lang = "fr-FR";
  recognition.interimResults = true;
  recognition.continuous = false;
  const microphone = $("#microphone");
  microphone.classList.add("listening");
  voiceStatus.textContent = "Je vous écoute…";
  let finalTranscript = "";
  recognition.onresult = (event) => {
    let interim = "";
    for (let index = event.resultIndex; index < event.results.length; index += 1) {
      const result = event.results[index];
      if (result.isFinal) finalTranscript += result[0].transcript;
      else interim += result[0].transcript;
    }
    input.value = `${finalTranscript}${interim}`;
    input.dispatchEvent(new Event("input"));
  };
  recognition.onerror = (event) => {
    voiceStatus.textContent = event.error === "not-allowed"
      ? "Autorisez le microphone dans votre navigateur."
      : "La dictée n'a pas abouti. Réessayez.";
  };
  recognition.onend = () => {
    recognition = null;
    microphone.classList.remove("listening");
    if (finalTranscript.trim()) {
      voiceStatus.textContent = "Texte dicté. Appuyez sur Envoyer pour continuer.";
      input.focus();
    } else if (voiceStatus.textContent === "Je vous écoute…") {
      voiceStatus.textContent = "";
    }
  };
  recognition.start();
});

render();
