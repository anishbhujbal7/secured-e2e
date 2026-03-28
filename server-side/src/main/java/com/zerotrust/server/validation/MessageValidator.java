package com.zerotrust.server.validation;

import com.zerotrust.server.model.AuthMessage;
import com.zerotrust.server.model.ChatMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Validator for incoming WebSocket signals.
 * Performs deep validation and basic sanitization.
 */
@Slf4j
@Component
public class MessageValidator {

    private static final int MAX_PAYLOAD_SIZE = 65536; // 64KB limit for encrypted payloads

    /**
     * Validates an AUTH message.
     * 
     * @param auth The message to validate
     * @throws IllegalArgumentException if validation fails
     */
    public void validateAuth(AuthMessage auth) {
        if (auth == null) {
            throw new IllegalArgumentException("Auth message cannot be null");
        }
        if (!StringUtils.hasText(auth.getClientId())) {
            throw new IllegalArgumentException("Client ID must be provided in AUTH message");
        }

        // Sanitize
        auth.setClientId(auth.getClientId().trim());

        if (auth.getClientId().length() > 64) {
            throw new IllegalArgumentException("Client ID exceeds maximum length (64 characters)");
        }

        if (!StringUtils.hasText(auth.getAttestation())) {
            throw new IllegalArgumentException("Attestation token must be provided in AUTH message");
        }
    }

    /**
     * Validates a CHAT message.
     * 
     * @param chat The message to validate
     * @throws IllegalArgumentException if validation fails
     */
    public void validateChat(ChatMessage chat) {
        if (chat == null) {
            throw new IllegalArgumentException("Chat message cannot be null");
        }
        if (!StringUtils.hasText(chat.getFrom())) {
            throw new IllegalArgumentException("Sender ID ('from') must be provided");
        }
        if (!StringUtils.hasText(chat.getTo())) {
            throw new IllegalArgumentException("Receiver ID ('to') must be provided");
        }
        if (chat.getPayload() == null) {
            throw new IllegalArgumentException("Message payload must be provided");
        }

        // Sanitize
        chat.setFrom(chat.getFrom().trim());
        chat.setTo(chat.getTo().trim());
        // We don't trim the payload as it might contain sensitive encrypted data with
        // possible leading/trailing whitespace (though Base64 shouldn't, better safe)

        if (getPayloadSize(chat.getPayload()) > MAX_PAYLOAD_SIZE) {
            throw new IllegalArgumentException("Payload exceeds maximum size (" + MAX_PAYLOAD_SIZE + " bytes)");
        }

        if (chat.getFrom().equalsIgnoreCase(chat.getTo())) {
            throw new IllegalArgumentException("Sender and receiver cannot be the same");
        }
    }

    private int getPayloadSize(Object payload) {
        if (payload == null) return 0;
        if (payload instanceof String) return ((String) payload).length();
        // rough estimate for complex objects
        return String.valueOf(payload).length();
    }
}
