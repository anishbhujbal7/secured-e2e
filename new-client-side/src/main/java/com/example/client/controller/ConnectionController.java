package com.example.client.controller;

import com.example.client.vault.VaultClient;
import com.example.client.websocket.RelayWebSocketClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/connection")
@RequiredArgsConstructor
@Slf4j
@CrossOrigin(origins = { "http://localhost:5173", "http://localhost:5174" }, allowCredentials = "true")
public class ConnectionController {

    private final VaultClient vaultClient;
    private final RelayWebSocketClient webSocketClient;
    private final com.example.client.websocket.E2EHandshakeService handshakeService;
    private final com.example.client.db.AttestationService attestationService;

    @PostMapping("/connect")
    public Map<String, Object> connect(@RequestBody Map<String, String> request) {
        String domain = request.get("domain");
        String clientId = request.get("clientId");
        String username = request.get("username");
        String mode = request.getOrDefault("mode", "normal");

        log.info("Request to connect to domain: {} as user: {} (username: {}) [Mode: {}]", domain, clientId, username,
                mode);

        try {
            String attestation;

            if ("secure".equalsIgnoreCase(mode)) {
                log.info("🚀 SECURE MODE: Requesting FRESH attestation from Vault");
                attestation = vaultClient.requestAttestation(domain);
                attestationService.saveAttestation(domain, attestation);
            } else {
                log.info("🚀 NORMAL MODE: Checking for cached attestation");
                java.util.Optional<String> cached = attestationService.getCachedAttestation(domain);
                if (cached.isPresent()) {
                    log.info("♻️  Found cached attestation in local database");
                    attestation = vaultClient.parseAndPrintAttestation(cached.get(), domain, true);
                } else {
                    log.info("❓ No cached attestation found. Fetching fresh one.");
                    attestation = vaultClient.requestAttestation(domain);
                    attestationService.saveAttestation(domain, attestation);
                }
            }

            // 2. Connect to relay server
            webSocketClient.connect(attestation, clientId, username);

            return Map.of(
                    "status", "SUCCESS",
                    "message", "Connection initiated in " + mode + " mode.");
        } catch (Exception e) {
            log.error("Failed to initiate connection", e);
            return Map.of(
                    "status", "ERROR",
                    "message", e.getMessage());
        }
    }

    @GetMapping("/messages")
    public java.util.List<java.util.Map<String, Object>> getMessages(@RequestParam String username) {
        return webSocketClient.getMessages(username);
    }

    @PostMapping("/send")
    public Map<String, Object> sendMessage(@RequestBody Map<String, String> request) {
        String to = request.get("to");
        String text = request.get("text");
        try {
            webSocketClient.sendMessage(to, text);
            return Map.of("status", "SUCCESS");
        } catch (Exception e) {
            return Map.of("status", "ERROR", "message", e.getMessage());
        }
    }

    @PostMapping("/handshake")
    public Map<String, Object> initiateHandshake(@RequestBody Map<String, String> request) {
        String peerId = request.get("peerId");
        String peerSigningPubKey = request.get("peerSigningPubKey");
        log.info("Request to initiate handshake with: {}", peerId);
        try {
            handshakeService.initiateHandshake(peerId, peerSigningPubKey);
            return Map.of(
                    "status", "SUCCESS",
                    "message", "Handshake initiated with " + peerId);
        } catch (Exception e) {
            log.error("Failed to initiate handshake", e);
            return Map.of(
                    "status", "ERROR",
                    "message", e.getMessage());
        }
    }

    @GetMapping("/handshake/check")
    public Map<String, Object> checkHandshake(@RequestParam String peerId) {
        return Map.of(
                "secured", handshakeService.getSessionKey(peerId) != null);
    }

    @GetMapping("/users")
    public Object discoverUsers(@RequestParam String domain) {
        try {
            // Bridge to the relay server's discovery endpoint
            String url = String.format("https://%s:8443/api/chat/users", domain);

            // Create an insecure RestTemplate for local self-signed certificates
            org.springframework.web.client.RestTemplate insecureRestTemplate = createInsecureRestTemplate();

            return insecureRestTemplate.getForObject(url, Object.class);
        } catch (Exception e) {
            log.error("Failed to discover users on domain: {}", domain, e);
            return java.util.Collections.emptyList();
        }
    }

    private org.springframework.web.client.RestTemplate createInsecureRestTemplate() throws Exception {
        javax.net.ssl.TrustManager[] trustAllCerts = new javax.net.ssl.TrustManager[] {
                new javax.net.ssl.X509TrustManager() {
                    public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                        return null;
                    }

                    public void checkClientTrusted(java.security.cert.X509Certificate[] certs, String authType) {
                    }

                    public void checkServerTrusted(java.security.cert.X509Certificate[] certs, String authType) {
                    }
                }
        };

        javax.net.ssl.SSLContext sc = javax.net.ssl.SSLContext.getInstance("SSL");
        sc.init(null, trustAllCerts, new java.security.SecureRandom());

        org.apache.hc.client5.http.impl.classic.CloseableHttpClient httpClient = org.apache.hc.client5.http.impl.classic.HttpClients
                .custom()
                .setConnectionManager(org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder
                        .create()
                        .setSSLSocketFactory(org.apache.hc.client5.http.ssl.SSLConnectionSocketFactoryBuilder.create()
                                .setSslContext(sc)
                                .setHostnameVerifier(org.apache.hc.client5.http.ssl.NoopHostnameVerifier.INSTANCE)
                                .build())
                        .build())
                .build();

        org.springframework.http.client.HttpComponentsClientHttpRequestFactory factory = new org.springframework.http.client.HttpComponentsClientHttpRequestFactory(
                httpClient);

        return new org.springframework.web.client.RestTemplate(factory);
    }

    @GetMapping("/status")
    public Map<String, Object> getStatus() {
        return Map.of(
                "connected", webSocketClient.isConnected(),
                "error", webSocketClient.getConnectionError() != null ? webSocketClient.getConnectionError() : "");
    }
}
