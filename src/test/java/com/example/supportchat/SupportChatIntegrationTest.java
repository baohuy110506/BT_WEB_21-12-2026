package com.example.supportchat;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.supportchat.dto.ChatMessageRequest;
import com.example.supportchat.dto.ChatMessageResponse;
import com.example.supportchat.dto.ClaimRoomRequest;
import com.example.supportchat.dto.CloseRoomRequest;
import com.example.supportchat.dto.CreateRoomRequest;
import com.example.supportchat.dto.RatingRequest;
import com.example.supportchat.dto.RoomSummaryResponse;
import com.example.supportchat.dto.SupportStatsResponse;
import com.example.supportchat.dto.TypingEventDto;
import com.example.supportchat.model.RoomStatus;
import com.example.supportchat.model.SenderRole;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.lang.reflect.Type;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SupportChatIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void fullCustomerSupportWebSocketLifecycle() throws Exception {
        CreateRoomRequest createReq = new CreateRoomRequest(
                "Nguyễn Văn Kiểm Thử",
                "test@example.com",
                "Hỗ trợ Kỹ thuật",
                "Tôi cần hỗ trợ kết nối WebSocket"
        );
        ResponseEntity<RoomSummaryResponse> createRes = restTemplate.postForEntity(
                "/api/rooms", createReq, RoomSummaryResponse.class);
        assertThat(createRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        RoomSummaryResponse createdRoom = createRes.getBody();
        assertThat(createdRoom).isNotNull();
        assertThat(createdRoom.id()).startsWith("SUP-");
        assertThat(createdRoom.status()).isEqualTo(RoomStatus.WAITING);

        String roomId = createdRoom.id();

        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        converter.setObjectMapper(mapper);
        stompClient.setMessageConverter(converter);

        String wsUrl = "ws://localhost:" + port + "/ws-support";
        StompSession session = stompClient
                .connectAsync(wsUrl, new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS);
        assertThat(session.isConnected()).isTrue();

        BlockingQueue<ChatMessageResponse> receivedMessages = new LinkedBlockingQueue<>();
        BlockingQueue<TypingEventDto> receivedTyping = new LinkedBlockingQueue<>();
        BlockingQueue<RoomSummaryResponse> receivedRoomStatuses = new LinkedBlockingQueue<>();

        session.subscribe("/topic/room/" + roomId, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return ChatMessageResponse.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                receivedMessages.add((ChatMessageResponse) payload);
            }
        });

        session.subscribe("/topic/room/" + roomId + "/typing", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return TypingEventDto.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                receivedTyping.add((TypingEventDto) payload);
            }
        });

        session.subscribe("/topic/room/" + roomId + "/status", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return RoomSummaryResponse.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                receivedRoomStatuses.add((RoomSummaryResponse) payload);
            }
        });

        Thread.sleep(200);

        session.send("/app/chat.send", new ChatMessageRequest(
                roomId, "Nguyễn Văn Kiểm Thử", SenderRole.CUSTOMER, "Xin chào nhân viên!"
        ));
        ChatMessageResponse customerMsg = receivedMessages.poll(5, TimeUnit.SECONDS);
        assertThat(customerMsg).isNotNull();
        assertThat(customerMsg.content()).isEqualTo("Xin chào nhân viên!");
        assertThat(customerMsg.senderRole()).isEqualTo(SenderRole.CUSTOMER);

        session.send("/app/chat.typing", new TypingEventDto(
                roomId, "Nguyễn Minh Anh", SenderRole.AGENT, true
        ));
        TypingEventDto typingEvent = receivedTyping.poll(5, TimeUnit.SECONDS);
        assertThat(typingEvent).isNotNull();
        assertThat(typingEvent.typing()).isTrue();
        assertThat(typingEvent.senderRole()).isEqualTo(SenderRole.AGENT);

        ResponseEntity<RoomSummaryResponse> claimRes = restTemplate.postForEntity(
                "/api/rooms/" + roomId + "/claim",
                new ClaimRoomRequest("Nguyễn Minh Anh"),
                RoomSummaryResponse.class);
        assertThat(claimRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(claimRes.getBody().status()).isEqualTo(RoomStatus.ACTIVE);
        assertThat(claimRes.getBody().assignedAgent()).isEqualTo("Nguyễn Minh Anh");

        ChatMessageResponse joinMsg = receivedMessages.poll(5, TimeUnit.SECONDS);
        assertThat(joinMsg).isNotNull();
        assertThat(joinMsg.senderRole()).isEqualTo(SenderRole.SYSTEM);
        assertThat(joinMsg.content()).contains("Nguyễn Minh Anh");

        RoomSummaryResponse activeStatus = receivedRoomStatuses.poll(5, TimeUnit.SECONDS);
        assertThat(activeStatus).isNotNull();
        assertThat(activeStatus.status()).isEqualTo(RoomStatus.ACTIVE);

        session.send("/app/chat.send", new ChatMessageRequest(
                roomId, "Nguyễn Minh Anh", SenderRole.AGENT, "Chào bạn, mình hỗ trợ ngay đây ạ!"
        ));
        ChatMessageResponse agentMsg = receivedMessages.poll(5, TimeUnit.SECONDS);
        assertThat(agentMsg).isNotNull();
        assertThat(agentMsg.senderRole()).isEqualTo(SenderRole.AGENT);
        assertThat(agentMsg.content()).isEqualTo("Chào bạn, mình hỗ trợ ngay đây ạ!");

        ResponseEntity<RoomSummaryResponse> closeRes = restTemplate.postForEntity(
                "/api/rooms/" + roomId + "/close",
                new CloseRoomRequest("Nguyễn Minh Anh"),
                RoomSummaryResponse.class);
        assertThat(closeRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(closeRes.getBody().status()).isEqualTo(RoomStatus.CLOSED);

        ResponseEntity<RoomSummaryResponse> rateRes = restTemplate.postForEntity(
                "/api/rooms/" + roomId + "/rating",
                new RatingRequest(5, "Hỗ trợ rất tốt!"),
                RoomSummaryResponse.class);
        assertThat(rateRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rateRes.getBody().rating()).isEqualTo(5);

        ResponseEntity<List<ChatMessageResponse>> historyRes = restTemplate.exchange(
                "/api/rooms/" + roomId + "/messages",
                HttpMethod.GET,
                null,
                new ParameterizedTypeReference<>() {});
        assertThat(historyRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(historyRes.getBody()).hasSizeGreaterThanOrEqualTo(5);

        ResponseEntity<SupportStatsResponse> statsRes = restTemplate.getForEntity(
                "/api/stats", SupportStatsResponse.class);
        assertThat(statsRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(statsRes.getBody()).isNotNull();
        assertThat(statsRes.getBody().closedRooms()).isGreaterThanOrEqualTo(1);
        assertThat(statsRes.getBody().averageRating()).isEqualTo(5.0);

        session.disconnect();
    }

    @Test
    void staticPagesAndValidationWorkCorrectly() {
        assertThat(restTemplate.getForEntity("/", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.getForEntity("/customer.html", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.getForEntity("/agent.html", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(restTemplate.getForEntity("/js/stomp-client.js", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);

        CreateRoomRequest invalidReq = new CreateRoomRequest("   ", "", "Kỹ thuật", "");
        ResponseEntity<String> badRes = restTemplate.postForEntity("/api/rooms", invalidReq, String.class);
        assertThat(badRes.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<String> notFoundRes = restTemplate.getForEntity("/api/rooms/SUP-NOTEXIST", String.class);
        assertThat(notFoundRes.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
