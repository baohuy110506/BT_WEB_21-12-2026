package com.example.supportchat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClaimRoomRequest(
        @NotBlank(message = "Tên nhân viên không được để trống")
        @Size(max = 100)
        String agentName
) {
}
