class SimpleStompClient {
  constructor(url, options = {}) {
    this.url = url;
    this.onConnect = options.onConnect || (() => {});
    this.onDisconnect = options.onDisconnect || (() => {});
    this.onFrame = options.onFrame || (() => {});
    this.reconnectDelayMs = options.reconnectDelayMs || 3000;

    this.ws = null;
    this.connected = false;
    this.manualDisconnect = false;
    this.subCounter = 0;
    this.subscriptions = new Map();
    this.reconnectTimer = null;
  }

  connect() {
    this.manualDisconnect = false;
    if (this.ws && (this.ws.readyState === WebSocket.OPEN || this.ws.readyState === WebSocket.CONNECTING)) {
      return;
    }

    this.ws = new WebSocket(this.url);

    this.ws.onopen = () => {
      const connectFrame = this._buildFrame("CONNECT", {
        "accept-version": "1.2,1.1,1.0",
        "heart-beat": "0,0"
      }, "");
      this._sendRaw(connectFrame);
    };

    this.ws.onmessage = (event) => {
      const data = event.data;
      if (!data || data === "\n" || data === "\r\n") {
        return;
      }
      const rawFrames = data.split("\0").filter((chunk) => chunk.trim().length > 0);
      for (const raw of rawFrames) {
        this.onFrame("IN", raw);
        const frame = this._parseFrame(raw);
        this._handleFrame(frame);
      }
    };

    this.ws.onclose = () => {
      const wasConnected = this.connected;
      this.connected = false;
      if (wasConnected) {
        this.onDisconnect();
      }
      if (!this.manualDisconnect) {
        clearTimeout(this.reconnectTimer);
        this.reconnectTimer = setTimeout(() => this.connect(), this.reconnectDelayMs);
      }
    };

    this.ws.onerror = () => {};
  }

  subscribe(destination, callback) {
    const id = "sub-" + (++this.subCounter);
    this.subscriptions.set(id, { destination, callback });
    if (this.connected) {
      this._sendSubscribe(id, destination);
    }
    return {
      id,
      unsubscribe: () => this.unsubscribe(id)
    };
  }

  unsubscribe(id) {
    if (!this.subscriptions.has(id)) return;
    this.subscriptions.delete(id);
    if (this.connected) {
      const frame = this._buildFrame("UNSUBSCRIBE", { id }, "");
      this._sendRaw(frame);
    }
  }

  send(destination, bodyObject) {
    if (!this.connected) {
      console.warn("STOMP not connected; cannot send to", destination);
      return false;
    }
    const body = typeof bodyObject === "string" ? bodyObject : JSON.stringify(bodyObject);
    const frame = this._buildFrame("SEND", {
      destination,
      "content-type": "application/json"
    }, body);
    this._sendRaw(frame);
    return true;
  }

  disconnect() {
    this.manualDisconnect = true;
    clearTimeout(this.reconnectTimer);
    if (this.ws && this.ws.readyState === WebSocket.OPEN) {
      const frame = this._buildFrame("DISCONNECT", {}, "");
      this._sendRaw(frame);
      this.ws.close(1000, "Client disconnect");
    }
    this.connected = false;
  }

  _sendSubscribe(id, destination) {
    const frame = this._buildFrame("SUBSCRIBE", { id, destination }, "");
    this._sendRaw(frame);
  }

  _sendRaw(frameStr) {
    if (this.ws && this.ws.readyState === WebSocket.OPEN) {
      this.onFrame("OUT", frameStr.replace(/\0$/, ""));
      this.ws.send(frameStr);
    }
  }

  _buildFrame(command, headers, body) {
    let out = command + "\n";
    for (const [k, v] of Object.entries(headers)) {
      out += `${k}:${v}\n`;
    }
    out += "\n" + (body || "") + "\0";
    return out;
  }

  _parseFrame(raw) {
    const normalized = raw.replace(/\r\n/g, "\n");
    const splitIdx = normalized.indexOf("\n\n");
    const headerPart = splitIdx >= 0 ? normalized.slice(0, splitIdx) : normalized;
    const body = splitIdx >= 0 ? normalized.slice(splitIdx + 2) : "";
    const lines = headerPart.split("\n");
    const command = (lines[0] || "").trim();
    const headers = {};
    for (let i = 1; i < lines.length; i++) {
      const colonIdx = lines[i].indexOf(":");
      if (colonIdx > 0) {
        const key = lines[i].slice(0, colonIdx).trim();
        const val = lines[i].slice(colonIdx + 1).trim();
        headers[key] = val;
      }
    }
    return { command, headers, body };
  }

  _handleFrame(frame) {
    if (frame.command === "CONNECTED") {
      this.connected = true;
      for (const [id, sub] of this.subscriptions.entries()) {
        this._sendSubscribe(id, sub.destination);
      }
      this.onConnect(frame);
    } else if (frame.command === "MESSAGE") {
      const subId = frame.headers["subscription"];
      const sub = this.subscriptions.get(subId);
      if (sub) {
        let parsed = frame.body;
        try {
          parsed = JSON.parse(frame.body);
        } catch (_) {}
        sub.callback(parsed, frame);
      }
    } else if (frame.command === "ERROR") {
      console.error("STOMP ERROR:", frame.headers.message, frame.body);
    }
  }
}

function buildWsUrl(path) {
  const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
  return `${protocol}//${window.location.host}${path}`;
}

function createFrameMonitor(containerId, maxFrames = 30) {
  const container = document.getElementById(containerId);
  if (!container) return () => {};
  const header = container.querySelector(".ws-monitor-header");
  const body = container.querySelector(".ws-monitor-body");
  const countEl = container.querySelector(".ws-frame-count");
  let count = 0;

  if (header) {
    header.addEventListener("click", () => {
      container.classList.toggle("collapsed");
    });
  }

  return (direction, rawFrame) => {
    count++;
    if (countEl) countEl.textContent = `(${count})`;
    if (!body) return;
    const el = document.createElement("div");
    el.className = `ws-frame ${direction === "OUT" ? "out" : "in"}`;
    const time = new Date().toLocaleTimeString("vi-VN", { hour12: false });
    const arrow = direction === "OUT" ? "▲ CLIENT → SERVER" : "▼ SERVER → CLIENT";
    el.innerHTML = `<div class="ws-frame-meta"><span>${arrow}</span><span>${time}</span></div><div>${escapeHtml(rawFrame)}</div>`;
    body.prepend(el);
    while (body.children.length > maxFrames) {
      body.removeChild(body.lastChild);
    }
  };
}

function escapeHtml(str) {
  return String(str)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function formatTime(isoString) {
  if (!isoString) return "";
  try {
    return new Date(isoString).toLocaleTimeString("vi-VN", {
      hour: "2-digit",
      minute: "2-digit"
    });
  } catch (_) {
    return "";
  }
}
