package com.zerotrust.server.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.server.model.ChatMessage;
import com.zerotrust.server.model.MessageEntity;
import com.zerotrust.server.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Service responsible for routing messages between clients.
 * 
 * Routing logic:
 * 1. If recipient is online -> forward immediately via WebSocket
 * 2. If recipient is offline -> store message in database
 * 3. When recipient reconnects -> deliver all offline messages
 * 4. After delivery -> mark as delivered and delete
 * 
 * The server never decrypts messages - it only relays encrypted payloads.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageRoutingService {

    private final SessionRegistry sessionRegistry;
    private final MessageRepository messageRepository;
    private final ObjectMapper objectMapper;
    private final AuditService auditService;

    /**
     * Routes a message to its recipient.
     * Supports both clientId and username-based routing.
     */
    @Transactional
    public void routeMessage(ChatMessage message) {
        String recipient = message.getTo();
        log.debug("Routing message: from={}, to={}", message.getFrom(), recipient);

        // Resolve username to clientId if needed
        String recipientClientId = resolveRecipient(recipient);

        if (sessionRegistry.isOnline(recipientClientId)) {
            // Recipient is online - forward immediately
            forwardMessageToOnlineClient(message, recipientClientId);
        } else {
            // Recipient is offline - store for later delivery
            storeOfflineMessage(message, recipientClientId);
        }
    }

    /**
     * Resolves a recipient identifier to a clientId.
     * If the recipient looks like a username (contains @), attempts to resolve it.
     * Falls back to treating it as a clientId if resolution fails.
     */
    private String resolveRecipient(String recipient) {
        if (recipient == null)
            return null;

        // Try to resolve as a direct username first (matches what frontend sends)
        String clientId = sessionRegistry.getClientIdByUsername(recipient);
        if (clientId != null) {
            log.debug("Resolved username {} to clientId {}", recipient, clientId);
            return clientId;
        }

        // Check if it's a domain-qualified username (e.g. alice@localhost)
        if (recipient.contains("@")) {
            log.warn("Recipient looks like qualified username but not found in registry: {}", recipient);
        }

        return recipient; // Fallback to treating as clientId
    }

    /**
     * Forwards a message to an online client via WebSocket.
     */
    private void forwardMessageToOnlineClient(ChatMessage message, String recipientClientId) {
        WebSocketSession session = sessionRegistry.getSession(recipientClientId);

        if (session == null || !session.isOpen()) {
            log.warn("Session for {} is not available, storing as offline message", recipientClientId);
            storeOfflineMessage(message, recipientClientId);
            return;
        }

        try {
            // Translate the 'from' ID from a cryptic clientId to a readable username if
            // possible
            // This ensures the recipient's UI can match the message to a known contact
            String fromUsername = sessionRegistry.getUsernameByClientId(message.getFrom());
            if (fromUsername != null) {
                log.debug("Translating sender ID {} to username {} for recipient", message.getFrom(), fromUsername);
                message.setFrom(fromUsername);
            }

            String json = objectMapper.writeValueAsString(message);
            session.sendMessage(new TextMessage(json));

            log.info("Message forwarded: from={}, to={} (resolved: {}), size={} bytes",
                    message.getFrom(), message.getTo(), recipientClientId, json.length());

            auditService.logMessageRouted(message.getFrom(), recipientClientId, getPayloadSize(message.getPayload()));

        } catch (Exception e) {
            log.error("Failed to forward message to {}: {}", recipientClientId, e.getMessage());
            // Store as offline message as fallback
            storeOfflineMessage(message, recipientClientId);
        }
    }

    /**
     * Stores a message for offline delivery.
     * Always stores with resolved clientId for reliable delivery.
     */
    private void storeOfflineMessage(ChatMessage message, String recipientClientId) {
        String payloadStr;
        if (message.getPayload() instanceof String) {
            payloadStr = (String) message.getPayload();
        } else {
            try {
                payloadStr = objectMapper.writeValueAsString(message.getPayload());
            } catch (Exception e) {
                log.error("Failed to serialize payload: {}", e.getMessage());
                payloadStr = String.valueOf(message.getPayload());
            }
        }

        MessageEntity entity = MessageEntity.builder()
                .sender(message.getFrom())
                .receiver(recipientClientId) // Store with resolved clientId
                .payload(payloadStr)
                .timestamp(LocalDateTime.now())
                .delivered(false)
                .build();

        messageRepository.save(entity);

        log.info("Message stored for offline delivery: from={}, to={} (resolved: {}), id={}",
                message.getFrom(), message.getTo(), recipientClientId, entity.getId());

        auditService.logMessageQueued(message.getFrom(), recipientClientId, getPayloadSize(message.getPayload()));
    }

    /**
     * Delivers all offline messages to a client when they reconnect.
     */
    @Transactional
    public void deliverOfflineMessages(String clientId) {
        List<MessageEntity> offlineMessages = messageRepository
                .findByReceiverAndDeliveredFalseOrderByTimestampAsc(clientId);

        if (offlineMessages.isEmpty()) {
            log.debug("No offline messages for client: {}", clientId);
            return;
        }

        log.info("Delivering {} offline messages to client: {}", offlineMessages.size(), clientId);

        WebSocketSession session = sessionRegistry.getSession(clientId);
        if (session == null || !session.isOpen()) {
            log.warn("Cannot deliver offline messages - session not available for: {}", clientId);
            return;
        }

        int delivered = 0;
        for (MessageEntity entity : offlineMessages) {
            try {
                // Convert to ChatMessage
                Object payload = entity.getPayload();
                // If it looks like JSON, try to deserialize it back to an object
                // so the client receives a structured object rather than a escaped JSON string
                if (payload instanceof String str && (str.startsWith("{") || str.startsWith("["))) {
                    try {
                        payload = objectMapper.readTree(str);
                    } catch (Exception e) {
                        // Not valid JSON or parse error, keep as string
                    }
                }

                ChatMessage message = ChatMessage.builder()
                        .from(entity.getSender())
                        .to(entity.getReceiver())
                        .payload(payload)
                        .messageId(entity.getId())
                        .build();

                String json = objectMapper.writeValueAsString(message);
                session.sendMessage(new TextMessage(json));

                // Mark as delivered
                messageRepository.markAsDelivered(entity.getId());
                delivered++;

                log.debug("Offline message delivered: id={}, from={}",
                        entity.getId(), entity.getSender());

                auditService.logMessageRouted(entity.getSender(), entity.getReceiver(), entity.getPayload().length());

            } catch (Exception e) {
                log.error("Failed to deliver offline message {}: {}", entity.getId(), e.getMessage());
            }
        }

        log.info("Delivered {}/{} offline messages to client: {}",
                delivered, offlineMessages.size(), clientId);

        // Clean up delivered messages
        messageRepository.deleteDeliveredMessages();
    }

    /**
     * Gets the count of offline messages for a client.
     */
    public long getOfflineMessageCount(String clientId) {
        return messageRepository.countByReceiverAndDeliveredFalse(clientId);
    }

    private int getPayloadSize(Object payload) {
        if (payload == null)
            return 0;
        if (payload instanceof String)
            return ((String) payload).length();
        try {
            return objectMapper.writeValueAsString(payload).length();
        } catch (Exception e) {
            return String.valueOf(payload).length();
        }
    }
}
