(() => {
  const wsStatusBadge = document.getElementById("wsStatusBadge");
  const agentNameInput = document.getElementById("agentNameInput");
  const roomListEl = document.getElementById("roomList");
  const filterTabs = document.getElementById("filterTabs");

  const statWaiting = document.getElementById("statWaiting");
  const statActive = document.getElementById("statActive");
  const statClosed = document.getElementById("statClosed");
  const statRating = document.getElementById("statRating");

  const emptyState = document.getElementById("emptyState");
  const agentChatPanel = document.getElementById("agentChatPanel");
  const activeRoomTitle = document.getElementById("activeRoomTitle");
  const activeRoomStatus = document.getElementById("activeRoomStatus");
  const activeRoomMeta = document.getElementById("activeRoomMeta");
  const claimRoomBtn = document.getElementById("claimRoomBtn");
  const closeRoomBtn = document.getElementById("closeRoomBtn");

  const agentMessages = document.getElementById("agentMessages");
  const agentTypingIndicator = document.getElementById("agentTypingIndicator");
  const agentMessageForm = document.getElementById("agentMessageForm");
  const agentMessageInput = document.getElementById("agentMessageInput");
  const agentSendBtn = document.getElementById("agentSendBtn");
  const quickReplies = document.getElementById("quickReplies");

  let roomsMap = new Map();
  let currentFilter = "ALL";
  let selectedRoomId = null;
  let activeRoomSubs = [];
  let typingTimeout = null;
  let isCurrentlyTyping = false;
  let remoteTypingTimer = null;

  const logFrame = createFrameMonitor("wsMonitor");

  const stomp = new SimpleStompClient(buildWsUrl("/ws-support"), {
    onFrame: logFrame,
    onConnect: () => {
      wsStatusBadge.className = "badge badge-connected";
      wsStatusBadge.innerHTML = '<span class="badge-dot"></span> Đã kết nối WebSocket';
    },
    onDisconnect: () => {
      wsStatusBadge.className = "badge badge-disconnected";
      wsStatusBadge.innerHTML = '<span class="badge-dot"></span> Mất kết nối — đang thử lại...';
    }
  });

  stomp.subscribe("/topic/agent/rooms", (roomSummary) => {
    roomsMap.set(roomSummary.id, roomSummary);
    renderRoomList();
    if (selectedRoomId === roomSummary.id) {
      renderActiveRoomHeader(roomSummary);
    }
  });

  stomp.subscribe("/topic/agent/stats", (stats) => {
    renderStats(stats);
  });

  stomp.connect();

  function getAgentName() {
    return agentNameInput.value.trim() || "Nhân viên hỗ trợ";
  }

  function renderStats(stats) {
    statWaiting.textContent = stats.waitingRooms;
    statActive.textContent = stats.activeRooms;
    statClosed.textContent = stats.closedRooms;
    statRating.textContent = stats.averageRating > 0 ? stats.averageRating.toFixed(1) : "-";
  }

  function statusBadgeHtml(status) {
    if (status === "WAITING") return '<span class="badge badge-waiting">Đang chờ</span>';
    if (status === "ACTIVE") return '<span class="badge badge-active">Đang hỗ trợ</span>';
    return '<span class="badge badge-closed">Đã đóng</span>';
  }

  function renderRoomList() {
    const rooms = Array.from(roomsMap.values())
      .filter((r) => currentFilter === "ALL" || r.status === currentFilter)
      .sort((a, b) => new Date(b.updatedAt) - new Date(a.updatedAt));

    if (rooms.length === 0) {
      roomListEl.innerHTML = '<div style="padding: 24px; text-align: center; color: var(--text-muted); font-size: 0.85rem;">Chưa có phiên hỗ trợ nào trong mục này.</div>';
      return;
    }

    roomListEl.innerHTML = rooms.map((r) => {
      const ratingStr = r.rating ? ` • ★ ${r.rating}/5` : "";
      return `
        <div class="room-item ${r.id === selectedRoomId ? "selected" : ""}" data-room-id="${escapeHtml(r.id)}">
          <div class="room-item-top">
            <span class="room-customer">${escapeHtml(r.customerName)}</span>
            ${statusBadgeHtml(r.status)}
          </div>
          <div class="room-topic">${escapeHtml(r.id)} • ${escapeHtml(r.topic)}${ratingStr}</div>
          <div class="room-preview">${escapeHtml(r.lastMessage || "Chưa có tin nhắn")}</div>
        </div>
      `;
    }).join("");

    roomListEl.querySelectorAll(".room-item").forEach((item) => {
      item.addEventListener("click", () => selectRoom(item.dataset.roomId));
    });
  }

  function renderActiveRoomHeader(room) {
    activeRoomTitle.textContent = `${room.customerName} (${room.id})`;
    if (room.status === "WAITING") {
      activeRoomStatus.className = "badge badge-waiting";
      activeRoomStatus.textContent = "Đang chờ";
    } else if (room.status === "ACTIVE") {
      activeRoomStatus.className = "badge badge-active";
      activeRoomStatus.textContent = "Đang hỗ trợ";
    } else {
      activeRoomStatus.className = "badge badge-closed";
      activeRoomStatus.textContent = "Đã kết thúc";
    }

    const parts = [
      `Chủ đề: ${room.topic}`,
      room.customerEmail ? `Email: ${room.customerEmail}` : null,
      room.assignedAgent ? `Phụ trách: ${room.assignedAgent}` : "Chưa có người phụ trách",
      room.rating ? `Đánh giá: ${room.rating}/5★${room.feedback ? ` ("${room.feedback}")` : ""}` : null
    ].filter(Boolean);
    activeRoomMeta.textContent = parts.join(" • ");

    const isClosed = room.status === "CLOSED";
    claimRoomBtn.classList.toggle("hidden", room.status !== "WAITING");
    closeRoomBtn.classList.toggle("hidden", isClosed);
    agentMessageInput.disabled = isClosed;
    agentSendBtn.disabled = isClosed;
    quickReplies.classList.toggle("hidden", isClosed);
  }

  function appendMessage(msg) {
    const row = document.createElement("div");
    if (msg.senderRole === "SYSTEM") {
      row.className = "msg-row system";
      row.innerHTML = `<div class="msg-bubble">${escapeHtml(msg.content)}</div>`;
    } else {
      const isOwn = msg.senderRole === "AGENT";
      row.className = `msg-row ${isOwn ? "own" : "other"}`;
      row.innerHTML = `
        <div class="msg-sender">${escapeHtml(msg.senderName)} ${isOwn ? "(Nhân viên)" : "(Khách hàng)"}</div>
        <div class="msg-bubble">${escapeHtml(msg.content)}</div>
        <div class="msg-time">${formatTime(msg.timestamp)}</div>
      `;
    }
    agentMessages.appendChild(row);
    agentMessages.scrollTop = agentMessages.scrollHeight;
  }

  function clearActiveRoomSubs() {
    activeRoomSubs.forEach((s) => s.unsubscribe());
    activeRoomSubs = [];
  }

  async function selectRoom(roomId) {
    const room = roomsMap.get(roomId);
    if (!room) return;

    selectedRoomId = roomId;
    renderRoomList();
    emptyState.classList.add("hidden");
    agentChatPanel.classList.remove("hidden");
    renderActiveRoomHeader(room);

    agentMessages.innerHTML = "";
    agentTypingIndicator.textContent = "";

    const res = await fetch(`/api/rooms/${encodeURIComponent(roomId)}/messages`);
    if (res.ok) {
      const history = await res.json();
      history.forEach(appendMessage);
    }

    clearActiveRoomSubs();
    activeRoomSubs.push(
      stomp.subscribe(`/topic/room/${roomId}`, (msg) => {
        appendMessage(msg);
      })
    );
    activeRoomSubs.push(
      stomp.subscribe(`/topic/room/${roomId}/typing`, (evt) => {
        if (evt.senderRole === "CUSTOMER") {
          clearTimeout(remoteTypingTimer);
          if (evt.typing) {
            agentTypingIndicator.textContent = `${evt.senderName || "Khách hàng"} đang nhập...`;
            remoteTypingTimer = setTimeout(() => {
              agentTypingIndicator.textContent = "";
            }, 3500);
          } else {
            agentTypingIndicator.textContent = "";
          }
        }
      })
    );
  }

  filterTabs.querySelectorAll(".filter-tab").forEach((tab) => {
    tab.addEventListener("click", () => {
      filterTabs.querySelectorAll(".filter-tab").forEach((t) => t.classList.remove("active"));
      tab.classList.add("active");
      currentFilter = tab.dataset.filter;
      renderRoomList();
    });
  });

  claimRoomBtn.addEventListener("click", async () => {
    if (!selectedRoomId) return;
    await fetch(`/api/rooms/${encodeURIComponent(selectedRoomId)}/claim`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ agentName: getAgentName() })
    });
  });

  closeRoomBtn.addEventListener("click", async () => {
    if (!selectedRoomId) return;
    if (!confirm("Kết thúc phiên hỗ trợ này?")) return;
    await fetch(`/api/rooms/${encodeURIComponent(selectedRoomId)}/close`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ closedBy: getAgentName() })
    });
  });

  quickReplies.querySelectorAll(".quick-reply-chip").forEach((chip) => {
    chip.addEventListener("click", () => {
      agentMessageInput.value = chip.dataset.text;
      agentMessageInput.focus();
    });
  });

  agentMessageForm.addEventListener("submit", (e) => {
    e.preventDefault();
    if (!selectedRoomId) return;
    const room = roomsMap.get(selectedRoomId);
    if (!room || room.status === "CLOSED") return;

    const content = agentMessageInput.value.trim();
    if (!content) return;

    const sent = stomp.send("/app/chat.send", {
      roomId: selectedRoomId,
      senderName: getAgentName(),
      senderRole: "AGENT",
      content
    });
    if (sent) {
      agentMessageInput.value = "";
      sendTyping(false);
    }
  });

  function sendTyping(typing) {
    if (!selectedRoomId) return;
    const room = roomsMap.get(selectedRoomId);
    if (!room || room.status === "CLOSED") return;
    if (isCurrentlyTyping === typing) return;
    isCurrentlyTyping = typing;
    stomp.send("/app/chat.typing", {
      roomId: selectedRoomId,
      senderName: getAgentName(),
      senderRole: "AGENT",
      typing
    });
  }

  agentMessageInput.addEventListener("input", () => {
    if (!selectedRoomId) return;
    sendTyping(true);
    clearTimeout(typingTimeout);
    typingTimeout = setTimeout(() => sendTyping(false), 1800);
  });

  async function loadInitialData() {
    const [roomsRes, statsRes] = await Promise.all([
      fetch("/api/rooms"),
      fetch("/api/stats")
    ]);
    if (roomsRes.ok) {
      const list = await roomsRes.json();
      roomsMap.clear();
      list.forEach((r) => roomsMap.set(r.id, r));
      renderRoomList();
    }
    if (statsRes.ok) {
      renderStats(await statsRes.json());
    }
  }

  loadInitialData();
})();
