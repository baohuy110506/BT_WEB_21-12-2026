package com.example.supportchat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateRoomRequest(
        @NotBlank(message = "Tên khách hàng không được để trống")
        @Size(max = 100, message = "Tên khách hàng tối đa 100 ký tự")
        String customerName,

        @Size(max = 150, message = "Email tối đa 150 ký tự")
        String customerEmail,

        @NotBlank(message = "Chủ đề hỗ trợ không được để trống")
        @Size(max = 100, message = "Chủ đề tối đa 100 ký tự")
        String topic,

        @Size(max = 2000, message = "Tin nhắn đầu tiên tối đa 2000 ký tự")
        String initialMessage
) {
}
