package com.example.supportchat.config;

import com.example.supportchat.model.ChatMessage;
import com.example.supportchat.model.ChatRoom;
import com.example.supportchat.model.MessageType;
import com.example.supportchat.model.RoomStatus;
import com.example.supportchat.model.SenderRole;
import com.example.supportchat.repository.ChatMessageRepository;
import com.example.supportchat.repository.ChatRoomRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner seedDemoSupportData(
            ChatRoomRepository roomRepository,
            ChatMessageRepository messageRepository) {
        return args -> {
            if (roomRepository.count() > 0) {
                return;
            }

            ChatRoom closedRoom = new ChatRoom("SUP-DEMO01", "Phạm Hoàng Nam", "nam.pham@example.com", "Đơn hàng & Giao nhận");
            closedRoom.setAssignedAgent("Nguyễn Minh Anh");
            closedRoom.setStatus(RoomStatus.CLOSED);
            closedRoom.setRating(5);
            closedRoom.setFeedback("Nhân viên phản hồi rất nhanh và nhiệt tình!");
            Instant past = Instant.now().minus(35, ChronoUnit.MINUTES);
            closedRoom.setCreatedAt(past);
            closedRoom.setUpdatedAt(past.plus(6, ChronoUnit.MINUTES));
            closedRoom.setClosedAt(past.plus(6, ChronoUnit.MINUTES));
            roomRepository.save(closedRoom);

            ChatMessage m1 = new ChatMessage("SUP-DEMO01", "Hệ thống", SenderRole.SYSTEM, MessageType.SYSTEM,
                    "Phiên hỗ trợ SUP-DEMO01 đã được tạo (Chủ đề: Đơn hàng & Giao nhận).");
            m1.setTimestamp(past);
            ChatMessage m2 = new ChatMessage("SUP-DEMO01", "Phạm Hoàng Nam", SenderRole.CUSTOMER, MessageType.CHAT,
                    "Chào shop, mình muốn kiểm tra trạng thái đơn hàng #DH-202688 ạ.");
            m2.setTimestamp(past.plus(1, ChronoUnit.MINUTES));
            ChatMessage m3 = new ChatMessage("SUP-DEMO01", "Nguyễn Minh Anh", SenderRole.AGENT, MessageType.CHAT,
                    "Chào anh Nam! Đơn hàng #DH-202688 đang được giao đến địa chỉ của anh trong hôm nay ạ.");
            m3.setTimestamp(past.plus(3, ChronoUnit.MINUTES));
            ChatMessage m4 = new ChatMessage("SUP-DEMO01", "Phạm Hoàng Nam", SenderRole.CUSTOMER, MessageType.CHAT,
                    "Cảm ơn bạn nhiều nhé!");
            m4.setTimestamp(past.plus(5, ChronoUnit.MINUTES));
            messageRepository.save(m1);
            messageRepository.save(m2);
            messageRepository.save(m3);
            messageRepository.save(m4);

            ChatRoom waitingRoom = new ChatRoom("SUP-DEMO02", "Trần Thị Lan", "lan.tran@example.com", "Thanh toán & Hóa đơn");
            Instant recent = Instant.now().minus(4, ChronoUnit.MINUTES);
            waitingRoom.setCreatedAt(recent);
            waitingRoom.setUpdatedAt(recent.plus(1, ChronoUnit.MINUTES));
            roomRepository.save(waitingRoom);

            ChatMessage w1 = new ChatMessage("SUP-DEMO02", "Hệ thống", SenderRole.SYSTEM, MessageType.SYSTEM,
                    "Phiên hỗ trợ SUP-DEMO02 đã được tạo (Chủ đề: Thanh toán & Hóa đơn). Vui lòng chờ trong giây lát, nhân viên hỗ trợ sẽ kết nối ngay.");
            w1.setTimestamp(recent);
            ChatMessage w2 = new ChatMessage("SUP-DEMO02", "Trần Thị Lan", SenderRole.CUSTOMER, MessageType.CHAT,
                    "Xin chào, mình vừa chuyển khoản nhưng hệ thống chưa cập nhật trạng thái thanh toán.");
            w2.setTimestamp(recent.plus(1, ChronoUnit.MINUTES));
            messageRepository.save(w1);
            messageRepository.save(w2);
        };
    }
}
