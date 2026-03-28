package com.zerotrust.server.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.WebSocketSession;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry for managing WebSocket sessions.
 * 
 * Maintains a mapping of clientId -> WebSocketSession for efficient
 * O(1) lookup when routing messages.
 * 
 * Also tracks connection metadata such as TLS version and cipher suite.
 */
@Slf4j
@Service
public class SessionRegistry {

    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, SessionMetadata> metadata = new ConcurrentHashMap<>();
    private final Map<String, String> usernameToClientId = new ConcurrentHashMap<>();

    /**
     * Registers a new session for a client.
     */
    public void registerSession(String clientId, WebSocketSession session) {
        sessions.put(clientId, session);

        // Extract TLS metadata from session attributes
        SessionMetadata meta = extractMetadata(session);
        metadata.put(clientId, meta);

        log.info("Session registered: clientId={}, sessionId={}, tls={}, cipher={}",
                clientId,
                session.getId(),
                meta.getTlsVersion(),
                meta.getCipherSuite());
    }

    /**
     * Registers a username mapping for a client.
     */
    public void registerUsername(String username, String clientId) {
        if (username != null && !username.isEmpty()) {
            usernameToClientId.put(username, clientId);
            log.info("Username registered: username={}, clientId={}", username, clientId);
        }
    }

    /**
     * Removes a session for a client.
     */
    public void removeSession(String clientId) {
        WebSocketSession session = sessions.remove(clientId);
        metadata.remove(clientId);

        // Remove username mapping if exists
        usernameToClientId.entrySet().removeIf(entry -> entry.getValue().equals(clientId));

        if (session != null) {
            log.info("Session removed: clientId={}, sessionId={}", clientId, session.getId());
        }
    }

    /**
     * Gets the session for a client.
     */
    public WebSocketSession getSession(String clientId) {
        return sessions.get(clientId);
    }

    /**
     * Gets the clientId for a username.
     */
    public String getClientIdByUsername(String username) {
        return usernameToClientId.get(username);
    }

    /**
     * Gets the username for a clientId.
     */
    public String getUsernameByClientId(String clientId) {
        return usernameToClientId.entrySet().stream()
                .filter(entry -> entry.getValue().equals(clientId))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    /**
     * Gets the session for a username.
     */
    public WebSocketSession getSessionByUsername(String username) {
        String clientId = usernameToClientId.get(username);
        return clientId != null ? sessions.get(clientId) : null;
    }

    /**
     * Checks if a client is currently online.
     */
    public boolean isOnline(String clientId) {
        WebSocketSession session = sessions.get(clientId);
        return session != null && session.isOpen();
    }

    /**
     * Gets the number of active sessions.
     */
    public int getActiveSessionCount() {
        return sessions.size();
    }

    /**
     * Gets metadata for a client's session.
     */
    public SessionMetadata getMetadata(String clientId) {
        return metadata.get(clientId);
    }

    /**
     * Extracts TLS metadata from the WebSocket session.
     */
    private SessionMetadata extractMetadata(WebSocketSession session) {
        // Note: Actual TLS metadata extraction depends on the underlying container
        // For now, we'll use placeholder values
        // In production, you would extract this from session.getAttributes() or
        // from the underlying SSL session

        return SessionMetadata.builder()
                .sessionId(session.getId())
                .tlsVersion("TLS (extracted from session)")
                .cipherSuite("Cipher (extracted from session)")
                .remoteAddress(session.getRemoteAddress() != null ? session.getRemoteAddress().toString() : "unknown")
                .build();
    }

    /**
     * Metadata about a WebSocket session.
     */
    @lombok.Data
    @lombok.Builder
    public static class SessionMetadata {
        private String sessionId;
        private String tlsVersion;
        private String cipherSuite;
        private String remoteAddress;
    }
}
