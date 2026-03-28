package com.zerotrust.server.config;

import com.zerotrust.server.websocket.SignalingHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * WebSocket configuration for real-time messaging.
 * 
 * Configures the WebSocket endpoint at /ws which is accessible on both
 * TLS ports (8443 and 9443).
 * 
 * Security:
 * - TLS encryption is enforced (wss://)
 * - First message MUST be AUTH
 * - Connection closed if AUTH not received within timeout
 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final SignalingHandler signalingHandler;

    @Value("${app.websocket.endpoint}")
    private String websocketEndpoint;

    @Value("${app.websocket.allowed-origins}")
    private String allowedOrigins;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(signalingHandler, websocketEndpoint)
                .setAllowedOrigins(allowedOrigins);

        // Note: In production, restrict allowed origins to specific domains
        // Example: .setAllowedOrigins("https://trusted-domain.com")
    }
}
