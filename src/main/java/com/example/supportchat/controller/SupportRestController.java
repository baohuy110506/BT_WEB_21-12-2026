package com.example.supportchat.controller;

import com.example.supportchat.dto.ChatMessageResponse;
import com.example.supportchat.dto.ClaimRoomRequest;
import com.example.supportchat.dto.CloseRoomRequest;
import com.example.supportchat.dto.CreateRoomRequest;
import com.example.supportchat.dto.RatingRequest;
import com.example.supportchat.dto.RoomSummaryResponse;
import com.example.supportchat.dto.SupportStatsResponse;
import com.example.supportchat.model.RoomStatus;
import com.example.supportchat.service.SupportChatService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class SupportRestController {

    private final SupportChatService supportChatService;

    public SupportRestController(SupportChatService supportChatService) {
        this.supportChatService = supportChatService;
    }

    @PostMapping("/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    public RoomSummaryResponse createRoom(@Valid @RequestBody CreateRoomRequest request) {
        return supportChatService.createRoom(request);
    }

    @GetMapping("/rooms")
    public List<RoomSummaryResponse> listRooms(@RequestParam(required = false) RoomStatus status) {
        return supportChatService.listRooms(status);
    }

    @GetMapping("/rooms/{roomId}")
    public RoomSummaryResponse getRoom(@PathVariable String roomId) {
        return supportChatService.getRoom(roomId);
    }

    @GetMapping("/rooms/{roomId}/messages")
    public List<ChatMessageResponse> getMessages(@PathVariable String roomId) {
        return supportChatService.getMessages(roomId);
    }

    @PostMapping("/rooms/{roomId}/claim")
    public RoomSummaryResponse claimRoom(
            @PathVariable String roomId,
            @Valid @RequestBody ClaimRoomRequest request) {
        return supportChatService.claimRoom(roomId, request.agentName());
    }

    @PostMapping("/rooms/{roomId}/close")
    public RoomSummaryResponse closeRoom(
            @PathVariable String roomId,
            @RequestBody(required = false) CloseRoomRequest request) {
        String closedBy = request != null ? request.closedBy() : null;
        return supportChatService.closeRoom(roomId, closedBy);
    }

    @PostMapping("/rooms/{roomId}/rating")
    public RoomSummaryResponse rateRoom(
            @PathVariable String roomId,
            @Valid @RequestBody RatingRequest request) {
        return supportChatService.rateRoom(roomId, request);
    }

    @GetMapping("/stats")
    public SupportStatsResponse getStats() {
        return supportChatService.getStats();
    }
}
