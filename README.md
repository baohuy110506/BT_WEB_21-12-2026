# SupportDesk LiveChat — Hệ thống Chat Hỗ trợ Khách hàng với WebSocket & Spring Boot

Dự án bài tập thực hành: **Tìm hiểu cơ chế hoạt động của WebSocket (RFC 6455)** và **vận dụng WebSocket (STOMP) + Spring Boot** xây dựng chức năng **Chat Hỗ trợ Khách hàng thời gian thực**.

> Xem báo cáo lý thuyết chi tiết về cơ chế hoạt động của WebSocket (Handshake, Data Framing, Ping/Pong, STOMP, SockJS và kiến trúc hệ thống) tại: **[docs/BAO_CAO_WEBSOCKET.md](docs/BAO_CAO_WEBSOCKET.md)**

---

## 1. Công nghệ sử dụng

- **Backend:** Java 21, Spring Boot 3.3.5 (`spring-boot-starter-web`, `spring-boot-starter-websocket`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`)
- **Giao thức thời gian thực:** WebSocket (RFC 6455) + STOMP 1.2 (+ hỗ trợ SockJS fallback tại `/ws-support-sockjs`)
- **Cơ sở dữ liệu:** H2 Database (lưu lịch sử phòng hỗ trợ & tin nhắn, có sẵn H2 Console tại `/h2-console`)
- **Frontend:** HTML5, CSS3, Vanilla JavaScript với STOMP 1.2 client tự viết (`stomp-client.js`, không phụ thuộc CDN) + **WebSocket STOMP Frame Monitor** tích hợp sẵn.

---

## 2. Chức năng chính

### Cổng Khách hàng (`/customer.html`)
- Tạo yêu cầu hỗ trợ mới theo chủ đề (Đơn hàng, Thanh toán, Kỹ thuật, Bảo hành, Tư vấn) kèm tin nhắn mở đầu.
- Tự động khôi phục phiên chat đang hoạt động nếu tải lại trang (`localStorage`).
- Nhắn tin 2 chiều thời gian thực qua WebSocket, hiển thị trạng thái phiên (`Đang chờ` → `Đang được hỗ trợ` → `Đã kết thúc`) và trạng thái **Nhân viên đang nhập...**.
- Kết thúc phiên và gửi **đánh giá 1–5 sao + nhận xét**.
- Quan sát trực tiếp các gói tin STOMP trong **WebSocket STOMP Frame Monitor**.

### Bảng điều khiển Nhân viên Hỗ trợ (`/agent.html`)
- Nhận thông báo phòng hỗ trợ mới **tức thời** qua `/topic/agent/rooms` (không cần reload hay polling).
- Lọc cuộc hội thoại theo trạng thái: `Tất cả`, `Chờ`, `Đang chat`, `Đã đóng`.
- **Tiếp nhận phiên hỗ trợ (Claim)**, gửi phản hồi thời gian thực, sử dụng **Câu trả lời nhanh (Quick Replies)**, xem trạng thái khách hàng đang nhập và **Kết thúc phiên**.
- Bảng thống kê trực tiếp (Đang chờ, Đang hỗ trợ, Đã đóng, Điểm đánh giá trung bình).

---

## 3. Cấu trúc thư mục

```text
├── docs/
│   └── BAO_CAO_WEBSOCKET.md              # Báo cáo lý thuyết cơ chế WebSocket & kiến trúc
├── pom.xml                               # Cấu hình Maven & Spring Boot 3.3.5
└── src/
    ├── main/
    │   ├── java/com/example/supportchat/
    │   │   ├── SupportChatApplication.java
    │   │   ├── config/
    │   │   │   ├── WebSocketConfig.java          # Cấu hình STOMP Broker & Endpoints
    │   │   │   ├── WebSocketEventListener.java   # Theo dõi Connect / Disconnect
    │   │   │   └── DataInitializer.java          # Dữ liệu mẫu demo
    │   │   ├── controller/
    │   │   │   ├── ChatWebSocketController.java  # @MessageMapping (/chat.send, /chat.typing)
    │   │   │   ├── SupportRestController.java    # REST API quản lý phòng, lịch sử, đánh giá
    │   │   │   └── GlobalExceptionHandler.java
    │   │   ├── dto/                              # Request / Response DTO records
    │   │   ├── model/                            # ChatRoom, ChatMessage, Enums
    │   │   ├── repository/                       # Spring Data JPA Repositories
    │   │   └── service/
    │   │       └── SupportChatService.java       # Nghiệp vụ & broadcast STOMP
    │   └── resources/
    │       ├── application.properties
    │       └── static/
    │           ├── index.html                    # Trang chủ & sơ đồ luồng
    │           ├── customer.html                 # Giao diện Khách hàng
    │           ├── agent.html                    # Giao diện Nhân viên hỗ trợ
    │           ├── css/style.css
    │           └── js/
    │               ├── stomp-client.js           # STOMP 1.2 client + Frame Monitor
    │               ├── customer.js
    │               └── agent.js
    └── test/
        └── java/com/example/supportchat/
            └── SupportChatIntegrationTest.java   # Kiểm thử REST + WebSocket STOMP thực tế
```

---

## 4. Hướng dẫn chạy & kiểm thử

### Yêu cầu
- **JDK 21+**
- **Apache Maven 3.9+** (hoặc chạy trực tiếp từ IntelliJ IDEA / VS Code)

### Chạy ứng dụng
```bash
mvn spring-boot:run
```

Sau khi khởi động thành công tại `http://localhost:8080`:
1. Mở trang chủ: `http://localhost:8080/`
2. Mở **Tab 1** — Cổng Khách hàng: `http://localhost:8080/customer.html`
3. Mở **Tab 2** — Bảng Nhân viên: `http://localhost:8080/agent.html`
4. Ở Tab 1, tạo phiên hỗ trợ mới → quan sát Tab 2 tự động hiển thị phiên mới trong hàng đợi.
5. Ở Tab 2, chọn phiên, bấm **Tiếp nhận hỗ trợ** và nhắn tin qua lại giữa hai tab.
6. Nhấn vào thanh **WebSocket STOMP Frame Monitor** ở góc dưới bên phải để xem chi tiết từng khung STOMP (`CONNECT`, `CONNECTED`, `SUBSCRIBE`, `SEND`, `MESSAGE`).
7. (Tuỳ chọn) Xem dữ liệu bảng `CHAT_ROOMS` và `CHAT_MESSAGES` tại `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:supportchatdb`, User: `sa`, Password: để trống).

### Chạy bộ kiểm thử tự động (Unit + WebSocket STOMP Integration Tests)
```bash
mvn test
```

---

## 5. Tham khảo API & WebSocket Endpoints

### WebSocket / STOMP
- **Native WebSocket Endpoint:** `ws://localhost:8080/ws-support`
- **SockJS Endpoint:** `http://localhost:8080/ws-support-sockjs`
- **Client → Server:**
  - `/app/chat.send` — Gửi tin nhắn `{ roomId, senderName, senderRole, content }`
  - `/app/chat.typing` — Trạng thái đang nhập `{ roomId, senderName, senderRole, typing }`
- **Server → Client (Subscriptions):**
  - `/topic/room/{roomId}` — Tin nhắn mới trong phòng
  - `/topic/room/{roomId}/status` — Cập nhật trạng thái phòng
  - `/topic/room/{roomId}/typing` — Sự kiện đang nhập
  - `/topic/agent/rooms` — Cập nhật danh sách phòng cho nhân viên
  - `/topic/agent/stats` — Cập nhật số liệu thống kê

### REST API
- `POST /api/rooms` — Tạo phiên hỗ trợ mới
- `GET /api/rooms?status=WAITING|ACTIVE|CLOSED` — Lấy danh sách phòng
- `GET /api/rooms/{roomId}` — Lấy thông tin chi tiết phòng
- `GET /api/rooms/{roomId}/messages` — Lấy lịch sử tin nhắn
- `POST /api/rooms/{roomId}/claim` — Nhân viên tiếp nhận phòng
- `POST /api/rooms/{roomId}/close` — Kết thúc phiên hỗ trợ
- `POST /api/rooms/{roomId}/rating` — Khách hàng gửi đánh giá 1–5 sao
- `GET /api/stats` — Lấy thống kê hệ thống
