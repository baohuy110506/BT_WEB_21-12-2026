package com.example.supportchat.controller;

import com.example.supportchat.dto.ChatMessageRequest;
import com.example.supportchat.dto.TypingEventDto;
import com.example.supportchat.service.SupportChatService;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

@Controller
public class ChatWebSocketController {

    private final SupportChatService supportChatService;

    public ChatWebSocketController(SupportChatService supportChatService) {
        this.supportChatService = supportChatService;
    }

    @MessageMapping("/chat.send")
    public void handleSendMessage(@Payload ChatMessageRequest request) {
        supportChatService.sendMessage(request);
    }

    @MessageMapping("/chat.typing")
    public void handleTyping(@Payload TypingEventDto typingEvent) {
        supportChatService.broadcastTyping(typingEvent);
    }
}
