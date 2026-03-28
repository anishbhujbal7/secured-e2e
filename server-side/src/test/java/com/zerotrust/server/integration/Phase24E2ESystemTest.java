package com.zerotrust.server.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.server.model.AuthMessage;
import com.zerotrust.server.model.ChatMessage;
import com.zerotrust.server.repository.ClientRepository;
import com.zerotrust.server.repository.MessageRepository;
import com.zerotrust.server.repository.VaultComplaintRepository;
import com.zerotrust.server.service.AuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public class Phase24E2ESystemTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private VaultComplaintRepository complaintRepository;

    @SpyBean
    private AuditService auditService;

    @org.springframework.boot.test.mock.mockito.MockBean
    private com.zerotrust.server.service.VaultAuthorityService vaultAuthorityService;

    private StandardWebSocketClient webSocketClient;

    @BeforeEach
    void setUp() {
        webSocketClient = new StandardWebSocketClient();
        clientRepository.deleteAll();
        messageRepository.deleteAll();
        complaintRepository.deleteAll();
        org.mockito.Mockito.when(vaultAuthorityService.verifyAttestation(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        clientRepository.deleteAll();
        messageRepository.deleteAll();
        complaintRepository.deleteAll();
    }

    @Test
    void testMessagingAndSecurityFlow() throws Exception {
        String wsUrl = "ws://localhost:" + port + "/ws";

        // 1. Test AUTH Timeout
        TestWebSocketHandler slowHandler = new TestWebSocketHandler("slow-client", false);
        WebSocketSession slowSession = webSocketClient.doHandshake(slowHandler, wsUrl).get(5, TimeUnit.SECONDS);

        // Wait for more than 10 seconds (the timeout)
        // Note: For testing, we might want to reduce the timeout in
        // application-test.yml if it takes too long.
        // But let's assume default 10s for now.
        Thread.sleep(11000);
        assertFalse(slowSession.isOpen(), "Session should be closed due to AUTH timeout");

        // 2. Test Message Before AUTH
        TestWebSocketHandler prematureHandler = new TestWebSocketHandler("premature-client", false);
        WebSocketSession prematureSession = webSocketClient.doHandshake(prematureHandler, wsUrl).get(5,
                TimeUnit.SECONDS);

        ChatMessage illicitMsg = ChatMessage.builder()
                .from("premature-client")
                .to("anyone")
                .payload("should fail")
                .build();
        illicitMsg.setType("MESSAGE");
        prematureSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(illicitMsg)));

        // Should receive an error or be closed
        String response = prematureHandler.responses.poll(5, TimeUnit.SECONDS);
        assertTrue(response == null || response.contains("ERROR") || !prematureSession.isOpen(),
                "Should not be able to send message before AUTH");
        prematureSession.close();

        // 3. Normal Messaging Flow with Encryption Relay Verification
        TestWebSocketHandler handlerA = new TestWebSocketHandler("client-a", true);
        TestWebSocketHandler handlerB = new TestWebSocketHandler("client-b", true);

        WebSocketSession sessionA = webSocketClient.doHandshake(handlerA, wsUrl).get(5, TimeUnit.SECONDS);
        WebSocketSession sessionB = webSocketClient.doHandshake(handlerB, wsUrl).get(5, TimeUnit.SECONDS);

        // Wait for AUTH ACKs
        handlerA.responses.poll(5, TimeUnit.SECONDS);
        handlerB.responses.poll(5, TimeUnit.SECONDS);

        String encryptedPayload = "BASE64_ENCRYPTED_DATA_SOMETHING_SECRET";
        ChatMessage msg = ChatMessage.builder()
                .from("client-a")
                .to("client-b")
                .payload(encryptedPayload)
                .build();
        msg.setType("MESSAGE");
        sessionA.sendMessage(new TextMessage(objectMapper.writeValueAsString(msg)));

        // Verify B receives EXACT payload (Relay check)
        String receivedByB = handlerB.responses.poll(5, TimeUnit.SECONDS);
        assertNotNull(receivedByB);
        assertTrue(receivedByB.contains(encryptedPayload), "Server must relay exact encrypted payload");

        verify(auditService).logMessageRouted(eq("client-a"), eq("client-b"), anyInt());

        sessionA.close();
        sessionB.close();
    }

    private class TestWebSocketHandler extends TextWebSocketHandler {
        private final String clientId;
        private final boolean autoAuth;
        public final BlockingQueue<String> responses = new LinkedBlockingQueue<>();

        public TestWebSocketHandler(String clientId, boolean autoAuth) {
            this.clientId = clientId;
            this.autoAuth = autoAuth;
        }

        @Override
        public void afterConnectionEstablished(WebSocketSession session) throws Exception {
            if (autoAuth) {
                AuthMessage auth = new AuthMessage();
                auth.setType("AUTH");
                auth.setClientId(clientId);
                auth.setAttestation("valid-attestation");
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(auth)));
            }
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            responses.add(message.getPayload());
        }
    }
}
