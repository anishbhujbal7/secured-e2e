package com.zerotrust.server.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.server.model.AckMessage;
import com.zerotrust.server.model.AuthMessage;
import com.zerotrust.server.model.ChatMessage;
import com.zerotrust.server.model.ClientEntity;
import com.zerotrust.server.model.SignalMessage;
import com.zerotrust.server.repository.ClientRepository;
import com.zerotrust.server.service.AuditService;
import com.zerotrust.server.service.MessageRoutingService;
import com.zerotrust.server.service.SessionRegistry;
import com.zerotrust.server.service.VaultAuthorityService;
import com.zerotrust.server.validation.MessageValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * WebSocket handler for signaling and message routing.
 * 
 * Connection lifecycle:
 * 1. Client connects via WebSocket
 * 2. Server waits for AUTH message (timeout: 10 seconds)
 * 3. If AUTH received -> register session, deliver offline messages
 * 4. If AUTH not received -> close connection
 * 5. Client sends MESSAGE -> route to recipient
 * 6. On disconnect -> unregister session, update client status
 * 
 * Security:
 * - TLS encryption enforced (wss://)
 * - AUTH required before any message routing
 * - Timeout mechanism to prevent unauthenticated connections
 */
@Slf4j
@Component
public class SignalingHandler extends TextWebSocketHandler {

    private final SessionRegistry sessionRegistry;
    private final MessageRoutingService messageRoutingService;
    private final ClientRepository clientRepository;
    private final ObjectMapper objectMapper;
    private final MessageValidator messageValidator;
    private final AuditService auditService;
    private final VaultAuthorityService vaultAuthorityService;

    @Value("${app.websocket.auth-timeout-seconds}")
    private int authTimeoutSeconds;

    private final Map<String, Boolean> authenticatedSessions = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);

    public SignalingHandler(SessionRegistry sessionRegistry, MessageRoutingService messageRoutingService,
            ClientRepository clientRepository, ObjectMapper objectMapper,
            MessageValidator messageValidator, AuditService auditService,
            VaultAuthorityService vaultAuthorityService) {
        this.sessionRegistry = sessionRegistry;
        this.messageRoutingService = messageRoutingService;
        this.clientRepository = clientRepository;
        this.objectMapper = objectMapper;
        this.messageValidator = messageValidator;
        this.auditService = auditService;
        this.vaultAuthorityService = vaultAuthorityService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        log.info("WebSocket connection established: sessionId={}, remoteAddress={}",
                session.getId(), session.getRemoteAddress());
        auditService.logConnection("UNKNOWN", session.getId(), String.valueOf(session.getRemoteAddress()));

        // Schedule timeout for authentication
        scheduler.schedule(() -> {
            if (!authenticatedSessions.getOrDefault(session.getId(), false)) {
                log.warn("Authentication timeout for session: {}", session.getId());
                try {
                    session.close(CloseStatus.POLICY_VIOLATION.withReason("Authentication timeout"));
                } catch (Exception e) {
                    log.error("Failed to close unauthenticated session: {}", e.getMessage());
                }
            }
        }, authTimeoutSeconds, TimeUnit.SECONDS);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String sessionId = session.getId();
        String payload = message.getPayload();
        log.debug("Received message: sessionId={}, size={} bytes", sessionId, payload.length());

        try {
            // Parse message
            SignalMessage signalMessage = objectMapper.readValue(payload, SignalMessage.class);

            // Handle based on type
            if (signalMessage instanceof AuthMessage) {
                handleAuthMessage(session, sessionId, (AuthMessage) signalMessage);
            } else if (signalMessage instanceof ChatMessage) {
                handleChatMessage(session, sessionId, (ChatMessage) signalMessage);
            } else {
                log.warn("Unknown message type received: {}", signalMessage.getClass().getSimpleName());
                sendAck(session, "ERROR", "Unknown message type");
            }

        } catch (Exception e) {
            log.error("Failed to process message: {}", e.getMessage(), e);
            sendAck(session, "ERROR", "Failed to process message: " + e.getMessage());
        }
    }

    /**
     * Handles AUTH message - first message from client.
     */
    private void handleAuthMessage(WebSocketSession session, String sessionId, AuthMessage authMessage)
            throws Exception {
        // Validate and sanitize
        messageValidator.validateAuth(authMessage);

        String clientId = authMessage.getClientId();
        String attestation = authMessage.getAttestation();
        String username = authMessage.getUsername();

        log.info("Authentication request: clientId={}, username={}, sessionId={}", 
                clientId, username != null ? username : "(none)", sessionId);

        // Verify Attestation (Identity Bound)
        if (!vaultAuthorityService.verifyAttestation(attestation, clientId)) {
            log.warn("Authentication failed: Invalid attestation for clientId={}", clientId);
            sendAck(session, "ERROR", "Invalid or expired Vault attestation");
            auditService.logAuthenticationFailure(clientId, sessionId, "Invalid attestation");
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        // Store clientId in session attributes for easy retrieval
        session.getAttributes().put("clientId", clientId);

        // Mark session as authenticated
        authenticatedSessions.put(sessionId, true);

        // Register session
        sessionRegistry.registerSession(clientId, session);

        // Register username mapping if provided
        if (username != null && !username.isEmpty()) {
            sessionRegistry.registerUsername(username, clientId);
        }

        // Update or create client entity
        ClientEntity client = clientRepository.findByClientId(clientId)
                .orElse(ClientEntity.builder()
                        .clientId(clientId)
                        .build());

        client.setConnected(true);
        client.setLastSeen(LocalDateTime.now());
        
        // Extract and save public key from attestation
        String publicKey = vaultAuthorityService.extractClientPublicKey(attestation);
        if (publicKey != null) {
            client.setSigningPublicKey(publicKey);
        }
        
        // Update username if provided
        if (username != null && !username.isEmpty()) {
            client.setUsername(username);
        }
        
        clientRepository.save(client);

        // Send acknowledgment
        sendAck(session, "SUCCESS", "Authentication successful");
        auditService.logAuthenticationSuccess(clientId, sessionId);

        // Deliver offline messages
        long offlineCount = messageRoutingService.getOfflineMessageCount(clientId);
        if (offlineCount > 0) {
            log.info("Client {} has {} offline messages", clientId, offlineCount);
            messageRoutingService.deliverOfflineMessages(clientId);
        }

        log.info("Client authenticated and registered: clientId={}", clientId);
    }

    /**
     * Handles CHAT message - message routing.
     */
    private void handleChatMessage(WebSocketSession session, String sessionId, ChatMessage chatMessage)
            throws Exception {
        // Check if session is authenticated
        if (!authenticatedSessions.getOrDefault(sessionId, false)) {
            log.warn("Unauthenticated session attempted to send message: {}", sessionId);
            sendAck(session, "ERROR", "Authentication required");
            return;
        }

        // Validate and sanitize
        messageValidator.validateChat(chatMessage);

        log.info("Routing message: from={}, to={}", chatMessage.getFrom(), chatMessage.getTo());

        // Route message
        messageRoutingService.routeMessage(chatMessage);

        // Send acknowledgment
        sendAck(session, "SUCCESS", "Message sent");
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        log.info("WebSocket connection closed: sessionId={}, status={}", session.getId(), status);

        // Find and unregister client
        String clientId = findClientIdBySession(session);
        if (clientId != null) {
            sessionRegistry.removeSession(clientId);
            authenticatedSessions.remove(session.getId());

            // Update client status
            clientRepository.findByClientId(clientId).ifPresent(client -> {
                client.setConnected(false);
                client.setLastSeen(LocalDateTime.now());
                clientRepository.save(client);
            });

            log.info("Client disconnected: clientId={}", clientId);
            auditService.logDisconnection(clientId, session.getId(), status.toString());
        } else {
            // Session was never authenticated
            authenticatedSessions.remove(session.getId());
            auditService.logDisconnection("UNKNOWN", session.getId(), status.toString());
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        log.error("WebSocket transport error: sessionId={}, error={}",
                session.getId(), exception.getMessage(), exception);
    }

    /**
     * Sends an acknowledgment message to the client.
     */
    private void sendAck(WebSocketSession session, String status, String message) {
        try {
            AckMessage ack = new AckMessage(status, message);
            String json = objectMapper.writeValueAsString(ack);
            session.sendMessage(new TextMessage(json));
        } catch (Exception e) {
            log.error("Failed to send ACK: {}", e.getMessage());
        }
    }

    /**
     * Finds the client ID associated with a session.
     */
    private String findClientIdBySession(WebSocketSession session) {
        Object clientIdObj = session.getAttributes().get("clientId");
        return clientIdObj != null ? clientIdObj.toString() : null;
    }
}
