package com.example.client.websocket;

import com.example.client.crypto.CryptoService;
import com.example.client.db.DatabaseManager;
import com.example.client.db.IdentityService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
@RequiredArgsConstructor
public class E2EHandshakeService {

    private final CryptoService cryptoService;
    private final IdentityService identityService;
    private final DatabaseManager databaseManager;

    @org.springframework.beans.factory.annotation.Autowired
    @Lazy
    private RelayWebSocketClient webSocketClient;

    private final Map<String, byte[]> sessionKeys = new ConcurrentHashMap<>();
    private final Map<String, HandshakeState> pendingHandshakes = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        loadSessionKeys();
    }

    private void loadSessionKeys() {
        String sql = "SELECT peer_id, key_blob FROM session_keys";
        try (java.sql.Connection conn = databaseManager.getConnection();
             java.sql.PreparedStatement pstmt = conn.prepareStatement(sql);
             java.sql.ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                sessionKeys.put(rs.getString("peer_id"), rs.getBytes("key_blob"));
            }
            log.info("Loaded {} session keys from database", sessionKeys.size());
        } catch (java.sql.SQLException e) {
            log.error("Failed to load session keys", e);
        }
    }

    public void initiateHandshake(String peerId, String peerSigningPubKeyBase64) throws Exception {
        log.info("Initiating E2E handshake with {}", peerId);

        KeyPair ephemeralPair = cryptoService.generateX25519KeyPair();
        String nonceA = Base64.getEncoder().encodeToString(java.security.SecureRandom.getSeed(16));

        String ephPubBase64 = Base64.getEncoder().encodeToString(cryptoService.getRawPublicKeyBytes(ephemeralPair.getPublic()));
        String ownSigningPubBase64 = Base64.getEncoder()
                .encodeToString(cryptoService.getRawPublicKeyBytes(identityService.getIdentity().signingKeyPair().getPublic()));

        String dataToSign = "E2E_INIT" + ephPubBase64 + nonceA + ownSigningPubBase64 + peerSigningPubKeyBase64;
        byte[] signature = cryptoService.sign(dataToSign.getBytes(StandardCharsets.UTF_8),
                identityService.getIdentity().signingKeyPair().getPrivate());

        Map<String, String> payload = Map.of(
                "type", "E2E_INIT",
                "ephemeralPubKey", ephPubBase64,
                "nonce", nonceA,
                "signingPubKey", ownSigningPubBase64,
                "signature", Base64.getEncoder().encodeToString(signature));

        pendingHandshakes.put(peerId, new HandshakeState(ephemeralPair, nonceA, peerSigningPubKeyBase64));
        webSocketClient.sendMessage(peerId, payload);
    }

    public void handleHandshakeMessage(String from, Map<String, Object> payload) throws Exception {
        String type = (String) payload.get("type");
        if ("E2E_INIT".equals(type)) {
            handleInit(from, payload);
        } else if ("E2E_RESPONSE".equals(type)) {
            handleResponse(from, payload);
        }
    }

    private void handleInit(String from, Map<String, Object> payload) throws Exception {
        log.info("Received E2E_INIT from {}", from);

        String ephPubBase64A = (String) payload.get("ephemeralPubKey");
        String nonceA = (String) payload.get("nonce");
        String signingPubBase64A = (String) payload.get("signingPubKey");
        String sigBase64A = (String) payload.get("signature");

        String ownSigningPubBase64B = Base64.getEncoder()
                .encodeToString(cryptoService.getRawPublicKeyBytes(identityService.getIdentity().signingKeyPair().getPublic()));
        String dataToVerify = "E2E_INIT" + ephPubBase64A + nonceA + signingPubBase64A + ownSigningPubBase64B;
        
        if (!cryptoService.verifyWithRawKey(dataToVerify.getBytes(StandardCharsets.UTF_8), Base64.getDecoder().decode(sigBase64A), Base64.getDecoder().decode(signingPubBase64A))) {
            log.error("Invalid signature in E2E_INIT from {}", from);
            return;
        }

        KeyPair ephemeralPairB = cryptoService.generateX25519KeyPair();
        String nonceB = Base64.getEncoder().encodeToString(java.security.SecureRandom.getSeed(16));
        String ephPubBase64B = Base64.getEncoder().encodeToString(cryptoService.getRawPublicKeyBytes(ephemeralPairB.getPublic()));

        String ownSigningPubB = ownSigningPubBase64B;
        String dataToSign = "E2E_RESPONSE" + ephPubBase64B + nonceB + nonceA + ownSigningPubB;
        byte[] signature = cryptoService.sign(dataToSign.getBytes(StandardCharsets.UTF_8),
                identityService.getIdentity().signingKeyPair().getPrivate());

        Map<String, String> responsePayload = Map.of(
                "type", "E2E_RESPONSE",
                "ephemeralPubKey", ephPubBase64B,
                "nonce", nonceB,
                "signingPubKey", ownSigningPubB,
                "signature", Base64.getEncoder().encodeToString(signature));

        webSocketClient.sendMessage(from, responsePayload);
        deriveAndStoreKey(from, ephemeralPairB.getPrivate(), ephPubBase64A, nonceA, nonceB);
    }

    private void handleResponse(String from, Map<String, Object> payload) throws Exception {
        log.info("Received E2E_RESPONSE from {}", from);
        HandshakeState state = pendingHandshakes.remove(from);
        if (state == null) {
            log.error("No pending handshake found for {}", from);
            return;
        }

        String ephPubBase64B = (String) payload.get("ephemeralPubKey");
        String nonceB = (String) payload.get("nonce");
        String signingPubBase64B = (String) payload.get("signingPubKey");
        String sigBase64B = (String) payload.get("signature");

        String dataToVerify = "E2E_RESPONSE" + ephPubBase64B + nonceB + state.ownNonce() + signingPubBase64B;
        
        if (!cryptoService.verifyWithRawKey(dataToVerify.getBytes(StandardCharsets.UTF_8), Base64.getDecoder().decode(sigBase64B), Base64.getDecoder().decode(signingPubBase64B))) {
            log.error("Invalid signature in E2E_RESPONSE from {}", from);
            return;
        }

        deriveAndStoreKey(from, state.ephemeralKeyPair().getPrivate(), ephPubBase64B, state.ownNonce(), nonceB);
    }

    private void deriveAndStoreKey(String peerId, java.security.PrivateKey ownPriv, String peerPubBase64, String nonceA,
            String nonceB) throws Exception {
        byte[] peerPubBytes = Base64.getDecoder().decode(peerPubBase64);
        byte[] sharedSecret = cryptoService.generateSharedSecretFromRaw(ownPriv, peerPubBytes);

        byte[] salt = (nonceA + nonceB).getBytes(StandardCharsets.UTF_8);
        byte[] sessionKey = cryptoService.deriveKey(sharedSecret, salt, "client-to-client-e2e-v1");

        sessionKeys.put(peerId, sessionKey);
        saveSessionKey(peerId, sessionKey);
        log.info("Session key derived and stored for peer: {}", peerId);
    }

    private void saveSessionKey(String peerId, byte[] sessionKey) {
        String sql = "INSERT OR REPLACE INTO session_keys (peer_id, key_blob) VALUES (?, ?)";
        try (java.sql.Connection conn = databaseManager.getConnection();
             java.sql.PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, peerId);
            pstmt.setBytes(2, sessionKey);
            pstmt.executeUpdate();
        } catch (java.sql.SQLException e) {
            log.error("Failed to persist session key", e);
        }
    }

    public byte[] getSessionKey(String peerId) {
        return sessionKeys.get(peerId);
    }

    private record HandshakeState(KeyPair ephemeralKeyPair, String ownNonce, String peerSigningPubKey) {
    }
}
