package com.example.supportchat.repository;

import com.example.supportchat.model.ChatMessage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findByRoomIdOrderByTimestampAscIdAsc(String roomId);

    Optional<ChatMessage> findFirstByRoomIdOrderByTimestampDescIdDesc(String roomId);

    long countByRoomId(String roomId);
}
