(() => {
  const STORAGE_KEY = "supportdesk_customer_room_id";

  const startSection = document.getElementById("startSection");
  const chatSection = document.getElementById("chatSection");
  const createRoomForm = document.getElementById("createRoomForm");
  const wsStatusBadge = document.getElementById("wsStatusBadge");

  const roomTitle = document.getElementById("roomTitle");
  const roomStatusBadge = document.getElementById("roomStatusBadge");
  const roomMeta = document.getElementById("roomMeta");
  const messagesContainer = document.getElementById("messagesContainer");
  const typingIndicator = document.getElementById("typingIndicator");
  const messageForm = document.getElementById("messageForm");
  const messageInput = document.getElementById("messageInput");
  const sendMsgBtn = document.getElementById("sendMsgBtn");
  const endChatBtn = document.getElementById("endChatBtn");
  const newChatBtn = document.getElementById("newChatBtn");

  const ratingBox = document.getElementById("ratingBox");
  const starContainer = document.getElementById("starContainer");
  const feedbackInput = document.getElementById("feedbackInput");
  const submitRatingBtn = document.getElementById("submitRatingBtn");
  const ratingSuccess = document.getElementById("ratingSuccess");

  let currentRoom = null;
  let selectedRating = 5;
  let roomSubs = [];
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
  stomp.connect();

  function updateStars(val) {
    selectedRating = val;
    starContainer.querySelectorAll(".star-btn").forEach((btn) => {
      btn.classList.toggle("active", Number(btn.dataset.star) <= val);
    });
  }
  updateStars(5);
  starContainer.querySelectorAll(".star-btn").forEach((btn) => {
    btn.addEventListener("click", () => updateStars(Number(btn.dataset.star)));
  });

  function clearRoomSubs() {
    roomSubs.forEach((s) => s.unsubscribe());
    roomSubs = [];
  }

  function renderRoomHeader(room) {
    currentRoom = room;
    roomTitle.textContent = `Phiên ${room.id} — ${room.topic}`;
    const agentText = room.assignedAgent ? `Nhân viên: ${room.assignedAgent}` : "Chưa có nhân viên tiếp nhận";
    roomMeta.textContent = `Khách hàng: ${room.customerName} • ${agentText}`;

    if (room.status === "WAITING") {
      roomStatusBadge.className = "badge badge-waiting";
      roomStatusBadge.textContent = "Đang chờ nhân viên";
    } else if (room.status === "ACTIVE") {
      roomStatusBadge.className = "badge badge-active";
      roomStatusBadge.textContent = "Đang được hỗ trợ";
    } else {
      roomStatusBadge.className = "badge badge-closed";
      roomStatusBadge.textContent = "Đã kết thúc";
    }

    const isClosed = room.status === "CLOSED";
    messageInput.disabled = isClosed;
    sendMsgBtn.disabled = isClosed;
    endChatBtn.classList.toggle("hidden", isClosed);
    newChatBtn.classList.toggle("hidden", !isClosed);

    if (isClosed) {
      ratingBox.classList.remove("hidden");
      if (room.rating) {
        updateStars(room.rating);
        feedbackInput.value = room.feedback || "";
        feedbackInput.disabled = true;
        submitRatingBtn.disabled = true;
        ratingSuccess.textContent = `Cảm ơn bạn đã đánh giá ${room.rating}/5 sao!`;
        ratingSuccess.classList.remove("hidden");
      } else {
        feedbackInput.disabled = false;
        submitRatingBtn.disabled = false;
        ratingSuccess.classList.add("hidden");
      }
    } else {
      ratingBox.classList.add("hidden");
    }
  }

  function appendMessage(msg) {
    const row = document.createElement("div");
    if (msg.senderRole === "SYSTEM") {
      row.className = "msg-row system";
      row.innerHTML = `<div class="msg-bubble">${escapeHtml(msg.content)}</div>`;
    } else {
      const isOwn = msg.senderRole === "CUSTOMER";
      row.className = `msg-row ${isOwn ? "own" : "other"}`;
      row.innerHTML = `
        <div class="msg-sender">${escapeHtml(msg.senderName)} ${isOwn ? "(Bạn)" : "(Hỗ trợ viên)"}</div>
        <div class="msg-bubble">${escapeHtml(msg.content)}</div>
        <div class="msg-time">${formatTime(msg.timestamp)}</div>
      `;
    }
    messagesContainer.appendChild(row);
    messagesContainer.scrollTop = messagesContainer.scrollHeight;
  }

  async function enterRoom(room) {
    startSection.classList.add("hidden");
    chatSection.classList.remove("hidden");
    localStorage.setItem(STORAGE_KEY, room.id);

    renderRoomHeader(room);
    messagesContainer.innerHTML = "";
    typingIndicator.textContent = "";

    const res = await fetch(`/api/rooms/${encodeURIComponent(room.id)}/messages`);
    if (res.ok) {
      const history = await res.json();
      history.forEach(appendMessage);
    }

    clearRoomSubs();
    roomSubs.push(
      stomp.subscribe(`/topic/room/${room.id}`, (msg) => {
        appendMessage(msg);
      })
    );
    roomSubs.push(
      stomp.subscribe(`/topic/room/${room.id}/status`, (updatedRoom) => {
        renderRoomHeader(updatedRoom);
      })
    );
    roomSubs.push(
      stomp.subscribe(`/topic/room/${room.id}/typing`, (evt) => {
        if (evt.senderRole === "AGENT") {
          clearTimeout(remoteTypingTimer);
          if (evt.typing) {
            typingIndicator.textContent = `${evt.senderName || "Nhân viên"} đang nhập...`;
            remoteTypingTimer = setTimeout(() => {
              typingIndicator.textContent = "";
            }, 3500);
          } else {
            typingIndicator.textContent = "";
          }
        }
      })
    );
  }

  createRoomForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const payload = {
      customerName: document.getElementById("customerName").value.trim(),
      customerEmail: document.getElementById("customerEmail").value.trim(),
      topic: document.getElementById("topic").value,
      initialMessage: document.getElementById("initialMessage").value.trim()
    };

    const btn = document.getElementById("startChatBtn");
    btn.disabled = true;
    try {
      const res = await fetch("/api/rooms", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload)
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        alert(err.message || "Không thể tạo phiên hỗ trợ");
        return;
      }
      const room = await res.json();
      await enterRoom(room);
    } finally {
      btn.disabled = false;
    }
  });

  messageForm.addEventListener("submit", (e) => {
    e.preventDefault();
    if (!currentRoom || currentRoom.status === "CLOSED") return;
    const content = messageInput.value.trim();
    if (!content) return;

    const sent = stomp.send("/app/chat.send", {
      roomId: currentRoom.id,
      senderName: currentRoom.customerName,
      senderRole: "CUSTOMER",
      content
    });
    if (sent) {
      messageInput.value = "";
      sendTyping(false);
    }
  });

  function sendTyping(typing) {
    if (!currentRoom || currentRoom.status === "CLOSED") return;
    if (isCurrentlyTyping === typing) return;
    isCurrentlyTyping = typing;
    stomp.send("/app/chat.typing", {
      roomId: currentRoom.id,
      senderName: currentRoom.customerName,
      senderRole: "CUSTOMER",
      typing
    });
  }

  messageInput.addEventListener("input", () => {
    if (!currentRoom || currentRoom.status === "CLOSED") return;
    sendTyping(true);
    clearTimeout(typingTimeout);
    typingTimeout = setTimeout(() => sendTyping(false), 1800);
  });

  endChatBtn.addEventListener("click", async () => {
    if (!currentRoom) return;
    if (!confirm("Bạn có chắc chắn muốn kết thúc phiên hỗ trợ này?")) return;
    await fetch(`/api/rooms/${encodeURIComponent(currentRoom.id)}/close`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ closedBy: currentRoom.customerName })
    });
  });

  newChatBtn.addEventListener("click", () => {
    localStorage.removeItem(STORAGE_KEY);
    clearRoomSubs();
    currentRoom = null;
    chatSection.classList.add("hidden");
    startSection.classList.remove("hidden");
    createRoomForm.reset();
  });

  submitRatingBtn.addEventListener("click", async () => {
    if (!currentRoom) return;
    const res = await fetch(`/api/rooms/${encodeURIComponent(currentRoom.id)}/rating`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        rating: selectedRating,
        feedback: feedbackInput.value.trim()
      })
    });
    if (res.ok) {
      const updated = await res.json();
      renderRoomHeader(updated);
    }
  });

  (async function restoreSession() {
    const savedId = localStorage.getItem(STORAGE_KEY);
    if (!savedId) return;
    try {
      const res = await fetch(`/api/rooms/${encodeURIComponent(savedId)}`);
      if (res.ok) {
        const room = await res.json();
        if (room.status !== "CLOSED") {
          await enterRoom(room);
        } else {
          localStorage.removeItem(STORAGE_KEY);
        }
      } else {
        localStorage.removeItem(STORAGE_KEY);
      }
    } catch (_) {}
  })();
})();
