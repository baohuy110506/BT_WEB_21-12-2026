package com.example.supportchat.dto;

import com.example.supportchat.model.ChatRoom;
import com.example.supportchat.model.RoomStatus;
import java.time.Instant;

public record RoomSummaryResponse(
        String id,
        String customerName,
        String customerEmail,
        String topic,
        String assignedAgent,
        RoomStatus status,
        Integer rating,
        String feedback,
        String lastMessage,
        long messageCount,
        Instant createdAt,
        Instant updatedAt,
        Instant closedAt
) {
    public static RoomSummaryResponse from(ChatRoom room, String lastMessage, long messageCount) {
        return new RoomSummaryResponse(
                room.getId(),
                room.getCustomerName(),
                room.getCustomerEmail(),
                room.getTopic(),
                room.getAssignedAgent(),
                room.getStatus(),
                room.getRating(),
                room.getFeedback(),
                lastMessage,
                messageCount,
                room.getCreatedAt(),
                room.getUpdatedAt(),
                room.getClosedAt()
        );
    }
}
