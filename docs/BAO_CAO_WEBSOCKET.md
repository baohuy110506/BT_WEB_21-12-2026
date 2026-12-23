# BÁO CÁO TÌM HIỂU CƠ CHẾ HOẠT ĐỘNG CỦA WEBSOCKET VÀ ỨNG DỤNG VỚI SPRING BOOT

**Đề tài:** Tìm hiểu cơ chế hoạt động của giao thức WebSocket (RFC 6455) và vận dụng WebSocket kết hợp Spring Boot xây dựng hệ thống Chat Hỗ trợ Khách hàng thời gian thực (**SupportDesk LiveChat**).

---

## 1. Đặt vấn đề & So sánh với các kỹ thuật giao tiếp Web truyền thống

Trong mô hình **HTTP truyền thống**, giao tiếp tuân theo cơ chế **Request – Response** bán song công (Half-Duplex): Client luôn phải là bên chủ động gửi yêu cầu (Request), sau đó Server mới trả về phản hồi (Response) và đóng (hoặc giữ chờ) kết nối. Server **không thể tự chủ động đẩy dữ liệu** (push) xuống Client khi có sự kiện mới (ví dụ: tin nhắn chat mới từ nhân viên hỗ trợ).

Để mô phỏng thời gian thực trên HTTP, các kỹ thuật cũ thường gặp nhiều hạn chế:

| Tiêu chí | Short Polling | Long Polling | Server-Sent Events (SSE) | **WebSocket (RFC 6455)** |
| :--- | :--- | :--- | :--- | :--- |
| **Chiều giao tiếp** | Client → Server (lặp lại) | Client → Server (giữ chờ) | 1 chiều (Server → Client) | **2 chiều đồng thời (Full-Duplex)** |
| **Giao thức truyền** | HTTP/1.1 | HTTP/1.1 | HTTP/1.1 hoặc HTTP/2 | TCP thuần sau khi HTTP Upgrade |
| **Chi phí Header** | Rất lớn (mỗi request gửi lại toàn bộ HTTP Header & Cookie) | Trung bình | Thấp (1 kết nối HTTP dài) | **Rất thấp** (chỉ 2–14 byte frame header) |
| **Độ trễ (Latency)** | Cao (phụ thuộc chu kỳ poll) | Thấp hơn Short Polling | Thấp | **Cực thấp (Real-time)** |
| **Kiểu dữ liệu** | Text / Binary | Text / Binary | Chỉ UTF-8 Text | **Text (UTF-8) & Binary** |
| **Phù hợp với** | Cập nhật không gấp | Thông báo ít thay đổi | Bảng giá, tin tức, log stream | **Chat, game online, cộng tác thời gian thực** |

---

## 2. Cơ chế hoạt động của WebSocket (RFC 6455)

WebSocket là một giao thức tầng ứng dụng hoạt động trực tiếp trên **TCP** (mặc định cổng `80` cho `ws://` và cổng `443` cho `wss://`), được chuẩn hóa tại **RFC 6455**. Vòng đời của một kết nối WebSocket gồm 4 giai đoạn chính:

```mermaid
sequenceDiagram
    participant C as Client (Trình duyệt)
    participant S as Server (Spring Boot)

    Note over C,S: Giai đoạn 1: Opening Handshake (HTTP Upgrade)
    C->>S: GET /ws-support HTTP/1.1<br/>Upgrade: websocket<br/>Connection: Upgrade<br/>Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==<br/>Sec-WebSocket-Version: 13
    S-->>C: HTTP/1.1 101 Switching Protocols<br/>Upgrade: websocket<br/>Connection: Upgrade<br/>Sec-WebSocket-Accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=

    Note over C,S: Giai đoạn 2: Full-Duplex Data Framing trên 1 kết nối TCP
    C->>S: WebSocket Frame (Masked, Text/STOMP SEND)
    S-->>C: WebSocket Frame (Unmasked, Text/STOMP MESSAGE)
    S-->>C: Server chủ động push tin nhắn mới bất kỳ lúc nào

    Note over C,S: Giai đoạn 3: Heartbeat (Giữ kết nối sống)
    S->>C: Ping Frame (Opcode 0x9)
    C-->>S: Pong Frame (Opcode 0xA)

    Note over C,S: Giai đoạn 4: Closing Handshake
    C->>S: Close Frame (Opcode 0x8, Code 1000)
    S-->>C: Close Frame (Opcode 0x8, Code 1000)
```

### 2.1. Opening Handshake (Bắt tay nâng cấp kết nối)

WebSocket tận dụng hạ tầng HTTP sẵn có (proxy, firewall, port 80/443) để khởi tạo kết nối bằng cơ chế **HTTP Upgrade**:

1. **Client gửi HTTP GET Request:**
   ```http
   GET /ws-support HTTP/1.1
   Host: localhost:8080
   Upgrade: websocket
   Connection: Upgrade
   Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==
   Sec-WebSocket-Version: 13
   ```
   - `Upgrade: websocket` và `Connection: Upgrade`: đề nghị nâng cấp kết nối từ HTTP sang WebSocket.
   - `Sec-WebSocket-Key`: chuỗi 16 byte ngẫu nhiên được mã hóa Base64 (để đảm bảo Server thực sự hiểu giao thức WebSocket, tránh phản hồi từ HTTP cache/proxy cũ).
   - `Sec-WebSocket-Version: 13`: phiên bản chuẩn RFC 6455.

2. **Server tính toán `Sec-WebSocket-Accept` và phản hồi `101 Switching Protocols`:**
   - Server nối chuỗi `Sec-WebSocket-Key` với hằng số định danh toàn cầu (GUID) của chuẩn RFC 6455:
     `258EAFA5-E914-47DA-95CA-C5AB0DC85B11`
   - Băm kết quả bằng **SHA-1**, sau đó mã hóa **Base64**:
     $$\text{Sec-WebSocket-Accept} = \text{Base64}\big(\text{SHA-1}(\text{Sec-WebSocket-Key} + \text{"258EAFA5-E914-47DA-95CA-C5AB0DC85B11"})\big)$$
   - Server trả về:
     ```http
     HTTP/1.1 101 Switching Protocols
     Upgrade: websocket
     Connection: Upgrade
     Sec-WebSocket-Accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=
     ```
   - Kể từ thời điểm này, giao thức HTTP kết thúc trên socket đó; cả hai bên trao đổi trực tiếp bằng các **WebSocket Frame** trên cùng kết nối TCP.

### 2.2. Cấu trúc khung dữ liệu (Data Framing)

Dữ liệu trong WebSocket không truyền theo kiểu HTTP Request/Response mà được đóng gói thành các **Frame** siêu nhẹ:

- **FIN (1 bit):** Cho biết đây có phải fragment cuối cùng của thông điệp hay không (`1` = kết thúc, `0` = còn mảnh tiếp theo).
- **RSV1, RSV2, RSV3 (3 bit):** Dành cho các phần mở rộng (như nén dữ liệu `permessage-deflate`).
- **Opcode (4 bit):** Xác định loại khung:
  - `0x0`: Continuation frame (khung tiếp nối)
  - `0x1`: Text frame (dữ liệu chuỗi UTF-8 — dùng cho JSON/STOMP)
  - `0x2`: Binary frame (dữ liệu nhị phân — ảnh, âm thanh, file)
  - `0x8`: Connection Close (yêu cầu đóng kết nối)
  - `0x9`: Ping (kiểm tra kết nối còn sống)
  - `0xA`: Pong (phản hồi lại Ping)
- **MASK (1 bit) & Masking-Key (4 byte):** Theo RFC 6455, mọi khung gửi từ **Client → Server** bắt buộc phải được che mặt nạ (`MASK = 1`, XOR từng byte payload với `Masking-Key`) nhằm phòng chống tấn công cache poisoning ở các proxy trung gian. Khung từ **Server → Client** không cần mask (`MASK = 0`).
- **Payload Length:** Độ dài dữ liệu (7 bit cho < 126 byte, mở rộng 16 bit hoặc 64 bit cho gói tin lớn).

### 2.3. Heartbeat (Ping / Pong) & Closing Handshake

- **Ping / Pong:** Giúp phát hiện kết nối bị đứt ngầm (half-open TCP connection) và giữ kết nối không bị NAT/Firewall tự ngắt khi nhàn rỗi.
- **Closing Handshake:** Một bên gửi khung `Close` (`0x8`) kèm mã trạng thái (ví dụ `1000` – đóng bình thường, `1001` – đóng tab trình duyệt, `1006` – ngắt bất thường); bên còn lại gửi khung `Close` xác nhận rồi đóng socket TCP.

### 2.4. Lưu ý Bảo mật WebSocket

- Sử dụng **`wss://`** (WebSocket over TLS) trên môi trường production để mã hóa toàn bộ lưu lượng, tránh nghe lén/chặn sửa dữ liệu.
- Kiểm tra header `Origin` tại server (`setAllowedOriginPatterns`) để phòng chống tấn công **Cross-Site WebSocket Hijacking (CSWSH)**.
- Kiểm tra dữ liệu đầu vào (validation) và chống **XSS** (escape HTML khi hiển thị tin nhắn trên giao diện).

---

## 3. WebSocket trong Spring Boot: STOMP & SockJS

### 3.1. Tại sao dùng STOMP trên nền WebSocket?

WebSocket thuần chỉ cung cấp đường ống truyền thông điệp thô (Text/Binary) — nó **không quy định** cách định tuyến tin nhắn tới phòng chat nào, ai đăng ký kênh nào, hay định dạng header ra sao.

**STOMP (Simple Text Oriented Messaging Protocol)** là giao thức con (sub-protocol) chạy trên WebSocket giúp giải quyết bài toán trên theo mô hình **Publish / Subscribe (Pub/Sub)** với các lệnh đơn giản:
- `CONNECT` / `CONNECTED`: Thiết lập phiên STOMP.
- `SUBSCRIBE` / `UNSUBSCRIBE`: Đăng ký/hủy đăng ký nhận tin từ một `destination` (ví dụ `/topic/room/SUP-A1B2C3`).
- `SEND`: Gửi thông điệp tới một `destination` của ứng dụng (ví dụ `/app/chat.send`).
- `MESSAGE`: Server đẩy thông điệp tới tất cả các client đang subscribe destination tương ứng.
- `DISCONNECT`: Ngắt phiên STOMP.

### 3.2. Vai trò của SockJS

Trong một số mạng doanh nghiệp hoặc proxy cũ chặn giao thức WebSocket, **SockJS** cung cấp cơ chế tự động chuyển dự phòng (fallback) sang HTTP Streaming hoặc Long Polling. Trong Spring Boot, ta có thể hỗ trợ đồng thời:
- `/ws-support`: Endpoint **Native WebSocket** (RFC 6455) cho trình duyệt hiện đại.
- `/ws-support-sockjs`: Endpoint có bật `.withSockJS()` cho môi trường cần fallback.

### 3.3. Kiến trúc xử lý thông điệp trong Spring Boot

```mermaid
flowchart LR
    C1["Khách hàng (customer.html)"] <-->|"WS + STOMP"| EP["StompEndpointRegistry<br/>/ws-support"]
    C2["Nhân viên (agent.html)"] <-->|"WS + STOMP"| EP
    EP -->|"SEND /app/chat.send"| CTRL["ChatWebSocketController<br/>@MessageMapping"]
    CTRL --> SVC["SupportChatService"]
    SVC --> DB[("H2 Database<br/>chat_rooms & chat_messages")]
    SVC -->|"SimpMessagingTemplate"| BRK["Simple Message Broker<br/>/topic/room/{id}<br/>/topic/agent/rooms<br/>/topic/agent/stats"]
    BRK -->|"MESSAGE frame"| C1
    BRK -->|"MESSAGE frame"| C2
```

---

## 4. Thiết kế & Vận dụng vào Hệ thống Chat Hỗ trợ Khách hàng

### 4.1. Mô hình dữ liệu (Entities)

1. **`ChatRoom` (`chat_rooms`)**:
   - `id`: Mã phiên hỗ trợ (VD: `SUP-A1B2C3`).
   - `customerName`, `customerEmail`, `topic`: Thông tin khách hàng và chủ đề hỗ trợ.
   - `assignedAgent`: Tên nhân viên tiếp nhận.
   - `status`: Trạng thái phiên (`WAITING` → `ACTIVE` → `CLOSED`).
   - `rating` (1–5), `feedback`: Đánh giá chất lượng hỗ trợ sau phiên chat.
   - `createdAt`, `updatedAt`, `closedAt`: Mốc thời gian.

2. **`ChatMessage` (`chat_messages`)**:
   - `id`, `roomId`, `senderName`, `senderRole` (`CUSTOMER`, `AGENT`, `SYSTEM`), `type` (`CHAT`, `SYSTEM`, `JOIN`, `LEAVE`), `content`, `timestamp`.

### 4.2. Bản đồ định tuyến STOMP Destinations

| Destination | Chiều | Mô tả |
| :--- | :--- | :--- |
| `/app/chat.send` | Client → Server | Gửi tin nhắn chat trong một phòng; server lưu DB và broadcast |
| `/app/chat.typing` | Client → Server | Gửi sự kiện đang gõ phím (`typing: true/false`) |
| `/topic/room/{roomId}` | Server → Clients | Nhận tin nhắn chat & thông báo hệ thống của phòng `{roomId}` |
| `/topic/room/{roomId}/status` | Server → Clients | Đồng bộ thay đổi trạng thái phòng (tiếp nhận, đóng, đánh giá) |
| `/topic/room/{roomId}/typing` | Server → Clients | Hiển thị trạng thái "đang nhập..." cho phía đối diện |
| `/topic/agent/rooms` | Server → Agents | Cập nhật danh sách hàng đợi phiên hỗ trợ thời gian thực |
| `/topic/agent/stats` | Server → Agents | Cập nhật số liệu thống kê (đang chờ, đang xử lý, đã đóng, sao TB) |

### 4.3. Điểm nổi bật phục vụ học tập & minh họa

- **WebSocket STOMP Frame Monitor**: Cả giao diện Khách hàng và Nhân viên đều tích hợp bảng theo dõi trực tiếp các khung STOMP (`CONNECT`, `CONNECTED`, `SUBSCRIBE`, `SEND`, `MESSAGE`) đi vào và đi ra kèm mốc thời gian thực, giúp sinh viên quan sát trực quan cơ chế hoạt động của WebSocket mà không cần mở công cụ ngoài.
- **Tự động kết nối lại (Auto-reconnect)**: Client STOMP tự động kết nối lại và đăng ký lại toàn bộ các topic nếu kết nối mạng tạm thời bị gián đoạn.
- **Lưu trữ bền vững trong phiên chạy**: Kết hợp REST API (tải lịch sử tin nhắn, quản lý vòng đời phiên) và WebSocket (truyền tải thời gian thực) theo đúng chuẩn kiến trúc thực tế.
