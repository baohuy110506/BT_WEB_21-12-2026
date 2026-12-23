package com.example.supportchat.dto;

import com.example.supportchat.model.ChatMessage;
import com.example.supportchat.model.MessageType;
import com.example.supportchat.model.SenderRole;
import java.time.Instant;

public record ChatMessageResponse(
        Long id,
        String roomId,
        String senderName,
        SenderRole senderRole,
        MessageType type,
        String content,
        Instant timestamp
) {
    public static ChatMessageResponse from(ChatMessage entity) {
        return new ChatMessageResponse(
                entity.getId(),
                entity.getRoomId(),
                entity.getSenderName(),
                entity.getSenderRole(),
                entity.getType(),
                entity.getContent(),
                entity.getTimestamp()
        );
    }
}
