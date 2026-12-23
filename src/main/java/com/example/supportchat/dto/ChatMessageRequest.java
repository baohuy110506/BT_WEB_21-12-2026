package com.example.supportchat.dto;

import com.example.supportchat.model.SenderRole;

public record ChatMessageRequest(
        String roomId,
        String senderName,
        SenderRole senderRole,
        String content
) {
}
