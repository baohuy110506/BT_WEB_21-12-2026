package com.example.supportchat.service;

import com.example.supportchat.config.WebSocketEventListener;
import com.example.supportchat.dto.ChatMessageRequest;
import com.example.supportchat.dto.ChatMessageResponse;
import com.example.supportchat.dto.CreateRoomRequest;
import com.example.supportchat.dto.RatingRequest;
import com.example.supportchat.dto.RoomSummaryResponse;
import com.example.supportchat.dto.SupportStatsResponse;
import com.example.supportchat.dto.TypingEventDto;
import com.example.supportchat.model.ChatMessage;
import com.example.supportchat.model.ChatRoom;
import com.example.supportchat.model.MessageType;
import com.example.supportchat.model.RoomStatus;
import com.example.supportchat.model.SenderRole;
import com.example.supportchat.repository.ChatMessageRepository;
import com.example.supportchat.repository.ChatRoomRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SupportChatService {

    private final ChatRoomRepository roomRepository;
    private final ChatMessageRepository messageRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final WebSocketEventListener webSocketEventListener;

    public SupportChatService(
            ChatRoomRepository roomRepository,
            ChatMessageRepository messageRepository,
            SimpMessagingTemplate messagingTemplate,
            WebSocketEventListener webSocketEventListener) {
        this.roomRepository = roomRepository;
        this.messageRepository = messageRepository;
        this.messagingTemplate = messagingTemplate;
        this.webSocketEventListener = webSocketEventListener;
    }

    @Transactional
    public RoomSummaryResponse createRoom(CreateRoomRequest request) {
        String roomId = "SUP-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
        String email = request.customerEmail() != null ? request.customerEmail().trim() : "";

        ChatRoom room = new ChatRoom(
                roomId,
                request.customerName().trim(),
                email,
                request.topic().trim()
        );
        roomRepository.save(room);

        ChatMessage welcomeMsg = new ChatMessage(
                roomId,
                "Hệ thống",
                SenderRole.SYSTEM,
                MessageType.SYSTEM,
                String.format("Phiên hỗ trợ %s đã được tạo (Chủ đề: %s). Vui lòng chờ trong giây lát, nhân viên hỗ trợ sẽ kết nối ngay.",
                        roomId, room.getTopic())
        );
        messageRepository.save(welcomeMsg);

        if (request.initialMessage() != null && !request.initialMessage().isBlank()) {
            ChatMessage firstMsg = new ChatMessage(
                    roomId,
                    room.getCustomerName(),
                    SenderRole.CUSTOMER,
                    MessageType.CHAT,
                    request.initialMessage().trim()
            );
            messageRepository.save(firstMsg);
            room.setUpdatedAt(firstMsg.getTimestamp());
            roomRepository.save(room);
        }

        RoomSummaryResponse summary = toSummary(room);
        broadcastRoomUpdate(summary);
        broadcastStats();
        return summary;
    }

    @Transactional(readOnly = true)
    public List<RoomSummaryResponse> listRooms(RoomStatus status) {
        List<ChatRoom> rooms = (status == null)
                ? roomRepository.findAllByOrderByUpdatedAtDesc()
                : roomRepository.findByStatusOrderByUpdatedAtDesc(status);
        return rooms.stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public RoomSummaryResponse getRoom(String roomId) {
        ChatRoom room = findRoomOrThrow(roomId);
        return toSummary(room);
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getMessages(String roomId) {
        findRoomOrThrow(roomId);
        return messageRepository.findByRoomIdOrderByTimestampAscIdAsc(roomId)
                .stream()
                .map(ChatMessageResponse::from)
                .toList();
    }

    @Transactional
    public ChatMessageResponse sendMessage(ChatMessageRequest request) {
        if (request.roomId() == null || request.roomId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu mã phòng chat");
        }
        if (request.content() == null || request.content().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nội dung tin nhắn không được để trống");
        }

        ChatRoom room = findRoomOrThrow(request.roomId());
        if (room.getStatus() == RoomStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Phiên hỗ trợ đã kết thúc");
        }

        SenderRole role = request.senderRole() != null ? request.senderRole() : SenderRole.CUSTOMER;
        String senderName = (request.senderName() != null && !request.senderName().isBlank())
                ? request.senderName().trim()
                : (role == SenderRole.AGENT ? "Nhân viên hỗ trợ" : room.getCustomerName());

        if (role == SenderRole.AGENT && room.getStatus() == RoomStatus.WAITING) {
            room.setStatus(RoomStatus.ACTIVE);
            room.setAssignedAgent(senderName);
        }

        ChatMessage saved = messageRepository.save(new ChatMessage(
                room.getId(),
                senderName,
                role,
                MessageType.CHAT,
                request.content().trim()
        ));

        room.setUpdatedAt(saved.getTimestamp());
        roomRepository.save(room);

        ChatMessageResponse response = ChatMessageResponse.from(saved);
        messagingTemplate.convertAndSend("/topic/room/" + room.getId(), response);

        RoomSummaryResponse summary = toSummary(room);
        broadcastRoomUpdate(summary);
        return response;
    }

    public void broadcastTyping(TypingEventDto typingEvent) {
        if (typingEvent == null || typingEvent.roomId() == null || typingEvent.roomId().isBlank()) {
            return;
        }
        messagingTemplate.convertAndSend("/topic/room/" + typingEvent.roomId() + "/typing", typingEvent);
    }

    @Transactional
    public RoomSummaryResponse claimRoom(String roomId, String agentName) {
        ChatRoom room = findRoomOrThrow(roomId);
        if (room.getStatus() == RoomStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể tiếp nhận phiên đã kết thúc");
        }

        String trimmedAgent = agentName.trim();
        room.setAssignedAgent(trimmedAgent);
        room.setStatus(RoomStatus.ACTIVE);
        room.setUpdatedAt(Instant.now());
        roomRepository.save(room);

        ChatMessage joinMsg = messageRepository.save(new ChatMessage(
                room.getId(),
                "Hệ thống",
                SenderRole.SYSTEM,
                MessageType.JOIN,
                String.format("Nhân viên %s đã tham gia hỗ trợ bạn.", trimmedAgent)
        ));

        messagingTemplate.convertAndSend("/topic/room/" + room.getId(), ChatMessageResponse.from(joinMsg));

        RoomSummaryResponse summary = toSummary(room);
        messagingTemplate.convertAndSend("/topic/room/" + room.getId() + "/status", summary);
        broadcastRoomUpdate(summary);
        broadcastStats();
        return summary;
    }

    @Transactional
    public RoomSummaryResponse closeRoom(String roomId, String closedBy) {
        ChatRoom room = findRoomOrThrow(roomId);
        if (room.getStatus() == RoomStatus.CLOSED) {
            return toSummary(room);
        }

        Instant now = Instant.now();
        room.setStatus(RoomStatus.CLOSED);
        room.setClosedAt(now);
        room.setUpdatedAt(now);
        roomRepository.save(room);

        String actor = (closedBy != null && !closedBy.isBlank()) ? closedBy.trim() : "Hệ thống";
        ChatMessage closeMsg = messageRepository.save(new ChatMessage(
                room.getId(),
                "Hệ thống",
                SenderRole.SYSTEM,
                MessageType.LEAVE,
                String.format("Phiên hỗ trợ đã được kết thúc bởi %s. Cảm ơn bạn đã liên hệ!", actor)
        ));

        messagingTemplate.convertAndSend("/topic/room/" + room.getId(), ChatMessageResponse.from(closeMsg));

        RoomSummaryResponse summary = toSummary(room);
        messagingTemplate.convertAndSend("/topic/room/" + room.getId() + "/status", summary);
        broadcastRoomUpdate(summary);
        broadcastStats();
        return summary;
    }

    @Transactional
    public RoomSummaryResponse rateRoom(String roomId, RatingRequest request) {
        ChatRoom room = findRoomOrThrow(roomId);
        room.setRating(request.rating());
        room.setFeedback(request.feedback() != null ? request.feedback().trim() : "");
        room.setUpdatedAt(Instant.now());
        roomRepository.save(room);

        RoomSummaryResponse summary = toSummary(room);
        messagingTemplate.convertAndSend("/topic/room/" + room.getId() + "/status", summary);
        broadcastRoomUpdate(summary);
        broadcastStats();
        return summary;
    }

    @Transactional(readOnly = true)
    public SupportStatsResponse getStats() {
        long waiting = roomRepository.countByStatus(RoomStatus.WAITING);
        long active = roomRepository.countByStatus(RoomStatus.ACTIVE);
        long closed = roomRepository.countByStatus(RoomStatus.CLOSED);
        long total = waiting + active + closed;

        List<ChatRoom> allRooms = roomRepository.findAll();
        double avgRating = allRooms.stream()
                .filter(r -> r.getRating() != null)
                .mapToInt(ChatRoom::getRating)
                .average()
                .orElse(0.0);
        avgRating = Math.round(avgRating * 10.0) / 10.0;

        return new SupportStatsResponse(
                waiting,
                active,
                closed,
                total,
                avgRating,
                webSocketEventListener.getActiveSessionCount()
        );
    }

    private ChatRoom findRoomOrThrow(String roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng hỗ trợ: " + roomId));
    }

    private RoomSummaryResponse toSummary(ChatRoom room) {
        String lastMsg = messageRepository.findFirstByRoomIdOrderByTimestampDescIdDesc(room.getId())
                .map(ChatMessage::getContent)
                .orElse("");
        long count = messageRepository.countByRoomId(room.getId());
        return RoomSummaryResponse.from(room, lastMsg, count);
    }

    private void broadcastRoomUpdate(RoomSummaryResponse summary) {
        messagingTemplate.convertAndSend("/topic/agent/rooms", summary);
    }

    private void broadcastStats() {
        messagingTemplate.convertAndSend("/topic/agent/stats", getStats());
    }
}
