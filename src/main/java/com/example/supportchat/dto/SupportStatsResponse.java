package com.example.supportchat.dto;

public record SupportStatsResponse(
        long waitingRooms,
        long activeRooms,
        long closedRooms,
        long totalRooms,
        double averageRating,
        int activeWebSocketSessions
) {
}
