package com.zerotrust.server.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Service for logging security and operational events.
 * Provides a specialized audit trail for forensic analysis.
 */
@Slf4j
@Service
public class AuditService {

    private static final String AUDIT_MARKER = "[AUDIT]";

    public void logConnection(String clientId, String sessionId, String remoteAddress) {
        log.info("{} CONNECTION: Client '{}' connected from {} (Session: {})",
                AUDIT_MARKER, clientId, remoteAddress, sessionId);
    }

    public void logDisconnection(String clientId, String sessionId, String reason) {
        log.info("{} DISCONNECTION: Client '{}' disconnected (Session: {}, Reason: {})",
                AUDIT_MARKER, clientId, sessionId, reason);
    }

    public void logAuthenticationSuccess(String clientId, String sessionId) {
        log.info("{} AUTH_SUCCESS: Client '{}' authenticated (Session: {})",
                AUDIT_MARKER, clientId, sessionId);
    }

    public void logAuthenticationFailure(String clientId, String sessionId, String reason) {
        log.warn("{} AUTH_FAILURE: Client '{}' failed authentication (Session: {}, Reason: {})",
                AUDIT_MARKER, clientId, sessionId, reason);
    }

    public void logMessageRouted(String from, String to, int payloadSize) {
        log.info("{} MESSAGE_ROUTED: From '{}' to '{}' (Size: {} bytes)",
                AUDIT_MARKER, from, to, payloadSize);
    }

    public void logMessageQueued(String from, String to, int payloadSize) {
        log.info("{} MESSAGE_QUEUED: From '{}' to offline recipient '{}' (Size: {} bytes)",
                AUDIT_MARKER, from, to, payloadSize);
    }

    public void logVaultRegistrationSuccess(String bindingId) {
        log.info("{} VAULT_REG_SUCCESS: Server registered with Vault (BindingID: {})",
                AUDIT_MARKER, bindingId);
    }

    public void logVaultRegistrationFailure(String error) {
        log.error("{} VAULT_REG_FAILURE: Failed to register with Vault: {}",
                AUDIT_MARKER, error);
    }

    public void logVaultComplaint(String clientId, String requestedTlsVersion, String reason) {
        log.warn("{} VAULT_COMPLAINT: Received complaint for client '{}': TLS={}, Reason={}",
                AUDIT_MARKER, clientId, requestedTlsVersion, reason);
    }
}
