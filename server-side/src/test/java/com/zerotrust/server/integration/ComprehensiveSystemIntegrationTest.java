package com.zerotrust.server.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.server.model.*;
import com.zerotrust.server.repository.ClientRepository;
import com.zerotrust.server.repository.MessageRepository;
import com.zerotrust.server.repository.VaultComplaintRepository;
import com.zerotrust.server.service.AuditService;
import com.zerotrust.server.service.VaultRegistrationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ComprehensiveSystemIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private VaultComplaintRepository complaintRepository;

    @Autowired
    private VaultRegistrationService registrationService;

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
    void testCompleteSystemFlow() throws Exception {
        // 1. Verify Vault Registration (Audit log check)
        assertTrue(registrationService.isRegistered(), "Server should be registered with Vault on startup");
        verify(auditService, atLeastOnce()).logVaultRegistrationSuccess(anyString());

        // 2. Client A and Client B Connection & Auth
        TestWebSocketHandler handlerA = new TestWebSocketHandler("client-a");
        TestWebSocketHandler handlerB = new TestWebSocketHandler("client-b");

        String wsUrl = "ws://localhost:" + port + "/ws";
        WebSocketSession sessionA = webSocketClient.doHandshake(handlerA, wsUrl).get(5, TimeUnit.SECONDS);
        WebSocketSession sessionB = webSocketClient.doHandshake(handlerB, wsUrl).get(5, TimeUnit.SECONDS);

        // Wait for AUTH ACKs
        String ackA = handlerA.responses.poll(5, TimeUnit.SECONDS);
        String ackB = handlerB.responses.poll(5, TimeUnit.SECONDS);

        assertNotNull(ackA);
        assertNotNull(ackB);
        assertTrue(ackA.contains("SUCCESS"));
        assertTrue(ackB.contains("SUCCESS"));

        verify(auditService, atLeastOnce()).logAuthenticationSuccess(eq("client-a"), anyString());
        verify(auditService, atLeastOnce()).logAuthenticationSuccess(eq("client-b"), anyString());

        // 3. Online Messaging: A -> B
        ChatMessage msg1 = ChatMessage.builder()
                .from("client-a")
                .to("client-b")
                .payload("Real-time hello")
                .build();
        msg1.setType("MESSAGE");
        sessionA.sendMessage(new TextMessage(objectMapper.writeValueAsString(msg1)));

        // A should get an ACK
        String ack1 = handlerA.responses.poll(5, TimeUnit.SECONDS);
        assertNotNull(ack1);
        assertTrue(ack1.contains("Message sent"));

        // Verify B receives it
        String receivedByB = handlerB.responses.poll(5, TimeUnit.SECONDS);
        assertNotNull(receivedByB);
        assertTrue(receivedByB.contains("Real-time hello"));
        verify(auditService).logMessageRouted(eq("client-a"), eq("client-b"), anyInt());

        // 4. Disconnect B and Offline Messaging: A -> B
        sessionB.close();
        Thread.sleep(1000); // Wait for session registry to update

        ChatMessage msg2 = ChatMessage.builder()
                .from("client-a")
                .to("client-b")
                .payload("Offline hello")
                .build();
        msg2.setType("MESSAGE");
        sessionA.sendMessage(new TextMessage(objectMapper.writeValueAsString(msg2)));

        // A should get an ACK that message is stored (locally or offline)
        String ackStore = handlerA.responses.poll(5, TimeUnit.SECONDS);
        assertNotNull(ackStore);
        assertTrue(ackStore.contains("Message sent"));
        verify(auditService).logMessageQueued(eq("client-a"), eq("client-b"), anyInt());

        // 5. Reconnect B and Receive Offline Message
        handlerB = new TestWebSocketHandler("client-b");
        sessionB = webSocketClient.doHandshake(handlerB, wsUrl).get(5, TimeUnit.SECONDS);

        // Wait for B to connect, auth, and receive offline message
        handlerB.responses.poll(5, TimeUnit.SECONDS); // AUTH ACK
        String receivedOffline = handlerB.responses.poll(5, TimeUnit.SECONDS);

        assertNotNull(receivedOffline);
        assertTrue(receivedOffline.contains("Offline hello"));

        // 6. Verify Health Endpoints
        ResponseEntity<Map> healthRes = restTemplate.getForEntity("/api/health", Map.class);
        assertEquals("UP", healthRes.getBody().get("status"));

        ResponseEntity<Map> sessionsRes = restTemplate.getForEntity("/api/health/sessions", Map.class);
        assertEquals(2, sessionsRes.getBody().get("active_sessions"));

        // 7. Security: Vault Complaint
        VaultComplaintRequest complaint = VaultComplaintRequest.builder()
                .clientId("client-a")
                .requestedTlsVersion("TLSv1.3")
                .reason("Security policy mismatch")
                .build();

        ResponseEntity<Map> complaintRes = restTemplate.postForEntity("/api/vault/complaint", complaint, Map.class);
        assertEquals("RECEIVED", complaintRes.getBody().get("status"));

        assertTrue(complaintRepository.count() > 0);
        verify(auditService).logVaultComplaint(eq("client-a"), eq("TLSv1.3"), anyString());

        sessionA.close();
        sessionB.close();
    }

    private class TestWebSocketHandler extends TextWebSocketHandler {
        private final String clientId;
        public final BlockingQueue<String> responses = new LinkedBlockingQueue<>();

        public TestWebSocketHandler(String clientId) {
            this.clientId = clientId;
        }

        @Override
        public void afterConnectionEstablished(WebSocketSession session) throws Exception {
            AuthMessage auth = new AuthMessage();
            auth.setType("AUTH");
            auth.setClientId(clientId);
            auth.setAttestation("valid-attestation");
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(auth)));
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            responses.add(message.getPayload());
        }
    }
}
