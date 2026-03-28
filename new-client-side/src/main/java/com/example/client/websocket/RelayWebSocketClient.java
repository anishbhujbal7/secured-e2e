package com.example.client.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.beans.factory.annotation.Autowired;

import com.example.client.crypto.CryptoService;
import com.example.client.db.HistoryService;
import java.io.IOException;
import java.util.Base64;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class RelayWebSocketClient extends TextWebSocketHandler {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final CryptoService cryptoService;
    private final HistoryService historyService;
    private WebSocketSession session;
    private String attestation;
    private boolean connected = false;
    private String connectionError;

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private E2EHandshakeService handshakeService;

    @Value("${relay.server.url}")
    private String relayUrl;

    private String customClientId;
    private String customUsername;

    public void connect(String attestation, String clientId, String username) {
        this.attestation = attestation;
        this.customClientId = clientId;
        this.customUsername = username;
        this.connectionError = null;
        log.info("Connecting to relay server at {} as {} (username: {})", relayUrl, clientId, username);
        try {
            StandardWebSocketClient client = new StandardWebSocketClient();

            // For development: Trust all certificates for WSS
            if (relayUrl.startsWith("wss")) {
                javax.net.ssl.SSLContext sslContext = javax.net.ssl.SSLContext.getInstance("TLS");
                sslContext.init(null, new javax.net.ssl.TrustManager[] {
                        new javax.net.ssl.X509TrustManager() {
                            public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                                return null;
                            }

                            public void checkClientTrusted(java.security.cert.X509Certificate[] certs,
                                    String authType) {
                            }

                            public void checkServerTrusted(java.security.cert.X509Certificate[] certs,
                                    String authType) {
                            }
                        }
                }, new java.security.SecureRandom());

                Map<String, Object> userProperties = new java.util.HashMap<>();
                userProperties.put("org.apache.tomcat.websocket.SSL_CONTEXT", sslContext);
                client.setUserProperties(userProperties);
            }

            client.execute(this, relayUrl).whenComplete((session, ex) -> {
                if (ex != null) {
                    log.error("Failed to connect to relay server: {}", ex.getMessage());
                    this.connectionError = ex.getMessage();
                } else {
                    log.info("WebSocket handshake successful.");
                }
            });
        } catch (Exception e) {
            log.error("Fatal error during connection initiation: {}", e.getMessage());
            this.connectionError = e.getMessage();
        }
    }

    public boolean isConnected() {
        return connected && session != null && session.isOpen();
    }

    public String getConnectionError() {
        return connectionError;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        this.session = session;
        log.info("WebSocket connection established with relay server.");
        authenticate();
    }

    private void authenticate() throws IOException {
        Map<String, String> authMessage = new java.util.HashMap<>();
        authMessage.put("type", "AUTH");
        authMessage.put("clientId", customClientId);
        authMessage.put("attestation", attestation);

        // If customUsername is provided, use it. Otherwise fallback to clientId if it
        // looks like a username.
        if (customUsername != null && !customUsername.isEmpty()) {
            authMessage.put("username", customUsername);
        } else if (customClientId != null && customClientId.contains("@")) {
            authMessage.put("username", customClientId);
        }

        String json = objectMapper.writeValueAsString(authMessage);
        session.sendMessage(new TextMessage(json));
        log.info("AUTH message sent for client: {} (username: {})", customClientId, customUsername);
    }

    @SuppressWarnings("unchecked")
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload();
        log.debug("Received message: {}", payload);
        Map<String, Object> map = objectMapper.readValue(payload, Map.class);
        String type = (String) map.get("type");

        if ("ACK".equals(type)) {
            handleAck(map);
        } else if ("MESSAGE".equals(type)) {
            handleIncomingMessage(map);
        }
    }

    private void handleAck(Map<String, Object> ack) {
        String status = (String) ack.get("status");
        String msg = (String) ack.get("message");
        if ("SUCCESS".equals(status)) {
            log.info("Relay Server ACK: {}", msg);
            this.connected = true;
        } else {
            log.error("Relay Server Error: {}", msg);
            this.connected = false;
            this.connectionError = msg;
            // Close connection on AUTH failure as per spec
            try {
                session.close(CloseStatus.POLICY_VIOLATION);
            } catch (IOException e) {
                log.error("Failed to close session", e);
            }
        }
    }

    private void handleIncomingMessage(Map<String, Object> message) {
        String from = (String) message.get("from");
        Object payload = message.get("payload");
        log.info("Message received from {}: {}", from, payload);

        // Check if it's a handshake message
        if (payload instanceof Map map) {
            String type = (String) map.get("type");
            if (type != null && (type.equals("E2E_INIT") || type.equals("E2E_RESPONSE"))) {
                try {
                    handshakeService.handleHandshakeMessage(from, map);
                    return; // Handshake messages are not part of chat history
                } catch (Exception e) {
                    log.error("Failed to handle handshake message from {}: {}", from, e.getMessage());
                }
            }

            // Check if it's an encrypted chat message
            if (Boolean.TRUE.equals(map.get("encrypted"))) {
                String encryptedDataBase64 = (String) map.get("data");
                byte[] sessionKey = handshakeService.getSessionKey(from);
                if (sessionKey != null && encryptedDataBase64 != null) {
                    try {
                        byte[] decrypted = cryptoService.decryptAESGCM(Base64.getDecoder().decode(encryptedDataBase64),
                                sessionKey);
                        payload = new String(decrypted, java.nio.charset.StandardCharsets.UTF_8);
                        log.info("Decrypted message from {}: {}", from, payload);
                    } catch (Exception e) {
                        log.error("Failed to decrypt message from {}: {}", from, e.getMessage());
                        payload = "[Error: Decryption Failed]";
                    }
                } else {
                    log.warn("Received encrypted message from {} but no session key exists", from);
                    payload = "[Error: No Session Key]";
                }
            }
        }

        // Store message in persistent history
        String peerId = from;
        String textContent = payload.toString();
        historyService.saveMessage(peerId, textContent, false);

        // Notify Frontend via WebSocket Bridge
        try {
            Map<String, Object> msgForFrontend = Map.of(
                    "from", from,
                    "messageText", textContent,
                    "isOutgoing", false,
                    "timestamp", System.currentTimeMillis());
            messagingTemplate.convertAndSend("/topic/messages", msgForFrontend);
            log.info("Bridged message to frontend for peer: {}", from);
        } catch (Exception e) {
            log.error("Failed to bridge message to frontend: {}", e.getMessage());
        }
    }

    public java.util.List<Map<String, Object>> getMessages(String username) {
        return historyService.getHistory(username);
    }

    public void sendMessage(String to, Object payload) throws IOException {
        Object finalPayload = payload;

        // Encrypt if it's a string and we have a session key
        if (payload instanceof String plaintext) {
            byte[] sessionKey = handshakeService.getSessionKey(to);
            if (sessionKey != null) {
                try {
                    byte[] encrypted = cryptoService
                            .encryptAESGCM(plaintext.getBytes(java.nio.charset.StandardCharsets.UTF_8), sessionKey);
                    finalPayload = Map.of(
                            "encrypted", true,
                            "data", Base64.getEncoder().encodeToString(encrypted));
                    log.info("Message to {} encrypted before sending", to);
                } catch (Exception e) {
                    log.error("Failed to encrypt message to {}: {}", to, e.getMessage());
                }
            }
        }

        Map<String, Object> message = Map.of(
                "type", "MESSAGE",
                "from", customClientId,
                "to", to,
                "payload", finalPayload);
        session.sendMessage(new TextMessage(objectMapper.writeValueAsString(message)));

        // Store in persistent history (always store plaintext for self)
        historyService.saveMessage(to, payload.toString(), true);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        log.warn("WebSocket connection closed: {}", status);
        this.connected = false;
        if (!status.equals(CloseStatus.NORMAL)) {
            this.connectionError = status.getReason() != null ? status.getReason()
                    : "Connection closed: " + status.getCode();
        }
        // Implement reconnection logic here if needed
    }
}
