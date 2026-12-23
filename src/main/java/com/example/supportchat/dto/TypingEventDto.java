package com.example.supportchat.dto;

import com.example.supportchat.model.SenderRole;

public record TypingEventDto(
        String roomId,
        String senderName,
        SenderRole senderRole,
        boolean typing
) {
}
