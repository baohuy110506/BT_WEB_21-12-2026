package com.example.supportchat.repository;

import com.example.supportchat.model.ChatRoom;
import com.example.supportchat.model.RoomStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, String> {

    List<ChatRoom> findAllByOrderByUpdatedAtDesc();

    List<ChatRoom> findByStatusOrderByUpdatedAtDesc(RoomStatus status);

    long countByStatus(RoomStatus status);
}
