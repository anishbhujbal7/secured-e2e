package com.zerotrust.server.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.server.model.AuthMessage;
import com.zerotrust.server.model.ChatMessage;
import com.zerotrust.server.repository.ClientRepository;
import com.zerotrust.server.repository.MessageRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for Phases 11-15: WebSocket & Messaging Core
 * 
 * Tests:
 * - WebSocket connection establishment
 * - Authentication flow
 * - Message routing
 * - Offline message delivery
 * - End-to-end messaging
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WebSocketIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private MessageRepository messageRepository;

    @org.springframework.boot.test.mock.mockito.MockBean
    private com.zerotrust.server.service.VaultAuthorityService vaultAuthorityService;

    private StandardWebSocketClient webSocketClient;

    @BeforeEach
    void setUp() {
        webSocketClient = new StandardWebSocketClient();
        org.mockito.Mockito.when(vaultAuthorityService.verifyAttestation(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString()))
            .thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        clientRepository.deleteAll();
        messageRepository.deleteAll();
    }

    @Test
    void testWebSocketConnection() throws Exception {
        CompletableFuture<Boolean> connected = new CompletableFuture<>();

        TextWebSocketHandler handler = new TextWebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) {
                connected.complete(true);
            }
        };

        String wsUrl = "ws://localhost:" + port + "/ws";
        WebSocketSession session = webSocketClient.doHandshake(handler, wsUrl).get(5, TimeUnit.SECONDS);

        assertTrue(connected.get(5, TimeUnit.SECONDS));
        assertTrue(session.isOpen());

        session.close();
    }

    @Test
    void testAuthenticationFlow() throws Exception {
        CompletableFuture<String> ackReceived = new CompletableFuture<>();

        TextWebSocketHandler handler = new TextWebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                AuthMessage authMsg = new AuthMessage();
                authMsg.setType("AUTH");
                authMsg.setClientId("test-user-auth");
                authMsg.setAttestation("test-attestation");

                String json = objectMapper.writeValueAsString(authMsg);
                session.sendMessage(new TextMessage(json));
            }

            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                ackReceived.complete(message.getPayload());
            }
        };

        String wsUrl = "ws://localhost:" + port + "/ws";
        WebSocketSession session = webSocketClient.doHandshake(handler, wsUrl).get(5, TimeUnit.SECONDS);

        String ack = ackReceived.get(5, TimeUnit.SECONDS);
        assertNotNull(ack);
        assertTrue(ack.contains("SUCCESS") || ack.contains("Authentication successful"));

        session.close();
    }

    @Test
    void testMessageRouting() throws Exception {
        CompletableFuture<String> messageReceived = new CompletableFuture<>();

        // Client 1 (sender)
        TextWebSocketHandler handler1 = new TextWebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                // Authenticate
                AuthMessage authMsg = new AuthMessage();
                authMsg.setType("AUTH");
                authMsg.setClientId("sender");
                authMsg.setAttestation("test-attestation");
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(authMsg)));

                // Wait a bit then send message
                Thread.sleep(500);

                ChatMessage chatMsg = ChatMessage.builder()
                        .from("sender")
                        .to("receiver")
                        .payload("Hello from sender")
                        .build();
                chatMsg.setType("MESSAGE");
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(chatMsg)));
            }
        };

        // Client 2 (receiver)
        TextWebSocketHandler handler2 = new TextWebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                AuthMessage authMsg = new AuthMessage();
                authMsg.setType("AUTH");
                authMsg.setClientId("receiver");
                authMsg.setAttestation("test-attestation");
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(authMsg)));
            }

            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                String payload = message.getPayload();
                if (payload.contains("MESSAGE") && payload.contains("Hello from sender")) {
                    messageReceived.complete(payload);
                }
            }
        };

        String wsUrl = "ws://localhost:" + port + "/ws";

        // Connect receiver first
        WebSocketSession session2 = webSocketClient.doHandshake(handler2, wsUrl).get(5, TimeUnit.SECONDS);
        Thread.sleep(500);

        // Connect sender
        WebSocketSession session1 = webSocketClient.doHandshake(handler1, wsUrl).get(5, TimeUnit.SECONDS);

        // Verify message was received
        String received = messageReceived.get(10, TimeUnit.SECONDS);
        assertNotNull(received);
        assertTrue(received.contains("Hello from sender"));

        session1.close();
        session2.close();
    }

    @Test
    void testOfflineMessageStorage() throws Exception {
        // Send message to offline user
        final CompletableFuture<Void> messageStatusAckReceived = new CompletableFuture<>();

        TextWebSocketHandler handler = new TextWebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                AuthMessage authMsg = new AuthMessage();
                authMsg.setType("AUTH");
                authMsg.setClientId("sender-offline-test");
                authMsg.setAttestation("test-attestation");
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(authMsg)));
            }

            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                String payload = message.getPayload();
                if (payload.contains("SUCCESS") && payload.contains("Authentication successful")) {
                    // 1. Authenticated -> now send the message
                    ChatMessage chatMsg = ChatMessage.builder()
                            .from("sender-offline-test")
                            .to("offline-user")
                            .payload("Message for offline user")
                            .build();
                    chatMsg.setType("MESSAGE");
                    session.sendMessage(new TextMessage(objectMapper.writeValueAsString(chatMsg)));
                } else if (payload.contains("SUCCESS") && payload.contains("Message sent")) {
                    // 2. Message routed -> now safe to signal completion
                    messageStatusAckReceived.complete(null);
                }
            }
        };

        String wsUrl = "ws://localhost:" + port + "/ws";
        WebSocketSession session = webSocketClient.doHandshake(handler, wsUrl).get(5, TimeUnit.SECONDS);

        messageStatusAckReceived.get(5, TimeUnit.SECONDS);

        // Verify message was stored
        long count = messageRepository.countByReceiverAndDeliveredFalse("offline-user");
        assertTrue(count > 0);

        session.close();
    }

    @Test
    void testSendMessageByUsername() throws Exception {
        CompletableFuture<String> messageReceived = new CompletableFuture<>();

        // Client 1 (sender)
        TextWebSocketHandler handler1 = new TextWebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                // Authenticate
                AuthMessage authMsg = new AuthMessage();
                authMsg.setType("AUTH");
                authMsg.setClientId("bob-client");
                authMsg.setAttestation("test-attestation");
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(authMsg)));

                // Wait a bit
                Thread.sleep(1000);

                // Send message to username
                ChatMessage chatMsg = ChatMessage.builder()
                        .from("bob-client")
                        .to("alice@localhost") // Send to username
                        .payload("Hello Alice!")
                        .build();
                chatMsg.setType("MESSAGE");
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(chatMsg)));
            }
        };

        // Client 2 (receiver)
        TextWebSocketHandler handler2 = new TextWebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                // Authenticate and register username
                AuthMessage authMsg = new AuthMessage();
                authMsg.setType("AUTH");
                authMsg.setClientId("alice-client");
                authMsg.setUsername("alice@localhost"); // Register username
                authMsg.setAttestation("test-attestation");
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(authMsg)));
            }

            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                String payload = message.getPayload();
                if (payload.contains("MESSAGE") && payload.contains("Hello Alice!")) {
                    messageReceived.complete(payload);
                }
            }
        };

        String wsUrl = "ws://localhost:" + port + "/ws";

        // Connect receiver first
        WebSocketSession session2 = webSocketClient.doHandshake(handler2, wsUrl).get(5, TimeUnit.SECONDS);
        Thread.sleep(1000);

        // Connect sender
        WebSocketSession session1 = webSocketClient.doHandshake(handler1, wsUrl).get(5, TimeUnit.SECONDS);

        // Verify message was received
        String received = messageReceived.get(10, TimeUnit.SECONDS);
        assertNotNull(received, "Message was not received by Alice");
        assertTrue(received.contains("Hello Alice!"));

        session1.close();
        session2.close();
    }
}
