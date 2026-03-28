package com.zerotrust.server.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.server.model.AuthMessage;
import com.zerotrust.server.model.ChatMessage;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.agreement.X25519Agreement;
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator;
import org.bouncycastle.crypto.params.*;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.Security;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for the 4-Phase E2E Handshake (X25519 + Ed25519).
 * 
 * This test simulates two clients (Alice and Bob) performing a full
 * cryptographic handshake and then exchanging an AES-GCM encrypted message,
 * all through the existing server messaging relay.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public class E2EHandshakeIntegrationTest {

    static {
        Security.addProvider(new BouncyCastleProvider());
    }

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @org.springframework.boot.test.mock.mockito.MockBean
    private com.zerotrust.server.service.VaultAuthorityService vaultAuthorityService;

    private StandardWebSocketClient webSocketClient;

    @BeforeEach
    void setUp() {
        webSocketClient = new StandardWebSocketClient();
        org.mockito.Mockito.when(vaultAuthorityService.verifyAttestation(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(true);
    }

    @Test
    void testFullE2EHandshakeAndSecureMessage() throws Exception {
        CompletableFuture<String> handshakeResponseReceived = new CompletableFuture<>();
        CompletableFuture<String> secureMessageReceived = new CompletableFuture<>();

        // 1. Generate Identity & Ephemeral keys for Alice
        AsymmetricCipherKeyPair aliceIdentityKeys = generateEd25519Keys();
        AsymmetricCipherKeyPair aliceEphKeys = generateX25519Keys();
        byte[] aliceNonce = new byte[16];
        new SecureRandom().nextBytes(aliceNonce);

        // 2. Generate Identity & Ephemeral keys for Bob
        AsymmetricCipherKeyPair bobIdentityKeys = generateEd25519Keys();
        AsymmetricCipherKeyPair bobEphKeys = generateX25519Keys();
        byte[] bobNonce = new byte[16];
        new SecureRandom().nextBytes(bobNonce);

        // Client 1: Alice (Initiator)
        TextWebSocketHandler aliceHandler = new TextWebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                AuthMessage auth = new AuthMessage();
                auth.setType("AUTH");
                auth.setClientId("alice");
                auth.setAttestation("valid-attestation");
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(auth)));
            }

            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                String payload = message.getPayload();
                if (payload.contains("E2E_RESPONSE")) {
                    handshakeResponseReceived.complete(payload);
                }
            }
        };

        // Client 2: Bob (Responder)
        TextWebSocketHandler bobHandler = new TextWebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                AuthMessage auth = new AuthMessage();
                auth.setType("AUTH");
                auth.setClientId("bob");
                auth.setAttestation("valid-attestation");
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(auth)));
            }

            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                String rawPayload = message.getPayload();

                com.zerotrust.server.model.SignalMessage signal = objectMapper.readValue(rawPayload,
                        com.zerotrust.server.model.SignalMessage.class);

                if (signal instanceof com.zerotrust.server.model.ChatMessage) {
                    com.zerotrust.server.model.ChatMessage chat = (com.zerotrust.server.model.ChatMessage) signal;
                    Object chatPayload = chat.getPayload();

                    if (String.valueOf(chatPayload).contains("E2E_INIT")) {
                        // Phase 2: Bob receives E2E_INIT and responds with E2E_RESPONSE
                        Map<String, Object> initPayload;
                        if (chatPayload instanceof Map) {
                            initPayload = (Map<String, Object>) chatPayload;
                        } else {
                            initPayload = objectMapper.readValue((String) chatPayload, Map.class);
                        }

                        String ephPkA_B64 = (String) initPayload.get("ephemeralPubKey");
                        String nonceA_B64 = (String) initPayload.get("nonce");

                        // Bob sends E2E_RESPONSE
                        String sigBody = "E2E_RESPONSE" +
                                Base64.getEncoder().encodeToString(
                                        ((X25519PublicKeyParameters) bobEphKeys.getPublic()).getEncoded())
                                +
                                Base64.getEncoder().encodeToString(bobNonce) +
                                nonceA_B64 + "bob" + "alice";

                        byte[] sig = sign(bobIdentityKeys.getPrivate(), sigBody.getBytes(StandardCharsets.UTF_8));

                        Map<String, String> responsePayload = Map.of(
                                "type", "E2E_RESPONSE",
                                "ephemeralPubKey",
                                Base64.getEncoder().encodeToString(
                                        ((X25519PublicKeyParameters) bobEphKeys.getPublic()).getEncoded()),
                                "nonce", Base64.getEncoder().encodeToString(bobNonce),
                                "signature", Base64.getEncoder().encodeToString(sig));

                        com.zerotrust.server.model.ChatMessage responseMsg = com.zerotrust.server.model.ChatMessage
                                .builder()
                                .from("bob").to("alice").payload(objectMapper.writeValueAsString(responsePayload))
                                .build();
                        responseMsg.setType("MESSAGE");
                        session.sendMessage(new TextMessage(objectMapper.writeValueAsString(responseMsg)));

                    } else if (String.valueOf(chatPayload).contains(":")) {
                        // Bob receives the secure message in Phase 4
                        secureMessageReceived.complete(rawPayload);
                    }
                }
            }
        };

        String wsUrl = "ws://localhost:" + port + "/ws";
        WebSocketSession bobSession = webSocketClient.doHandshake(bobHandler, wsUrl).get(5, TimeUnit.SECONDS);
        WebSocketSession aliceSession = webSocketClient.doHandshake(aliceHandler, wsUrl).get(5, TimeUnit.SECONDS);

        // Phase 1: Alice initiates handshake
        String sigBody = "E2E_INIT" +
                Base64.getEncoder().encodeToString(((X25519PublicKeyParameters) aliceEphKeys.getPublic()).getEncoded())
                +
                Base64.getEncoder().encodeToString(aliceNonce) +
                "alice" + "bob";
        byte[] sig = sign(aliceIdentityKeys.getPrivate(), sigBody.getBytes(StandardCharsets.UTF_8));

        Map<String, String> initPayload = Map.of(
                "type", "E2E_INIT",
                "ephemeralPubKey",
                Base64.getEncoder().encodeToString(((X25519PublicKeyParameters) aliceEphKeys.getPublic()).getEncoded()),
                "nonce", Base64.getEncoder().encodeToString(aliceNonce),
                "signature", Base64.getEncoder().encodeToString(sig));

        ChatMessage initMsg = ChatMessage.builder()
                .from("alice").to("bob").payload(objectMapper.writeValueAsString(initPayload)).build();
        initMsg.setType("MESSAGE");
        aliceSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(initMsg)));

        // Phase 3: Alice receives Bob's response and derives keys
        String responseRaw = handshakeResponseReceived.get(5, TimeUnit.SECONDS);
        com.zerotrust.server.model.SignalMessage signal = objectMapper.readValue(responseRaw,
                com.zerotrust.server.model.SignalMessage.class);
        com.zerotrust.server.model.ChatMessage responseMsg = (com.zerotrust.server.model.ChatMessage) signal;
        Object respPayloadObj = responseMsg.getPayload();
        Map<String, Object> responsePayload;
        if (respPayloadObj instanceof Map) {
            responsePayload = (Map<String, Object>) respPayloadObj;
        } else {
            responsePayload = objectMapper.readValue((String) respPayloadObj, Map.class);
        }

        byte[] ephPkB = Base64.getDecoder().decode((String) responsePayload.get("ephemeralPubKey"));
        byte[] nonceB = Base64.getDecoder().decode((String) responsePayload.get("nonce"));

        // Key Derivation (Alice)
        byte[] sharedSecret = computeSharedSecret(aliceEphKeys.getPrivate(), new X25519PublicKeyParameters(ephPkB, 0));
        byte[] sessionKey = deriveSessionKey(sharedSecret, aliceNonce, nonceB);

        // Phase 4: Alice sends encrypted message
        String plaintext = "Hello Bob! This is an E2E encrypted message.";
        String encrypted = encrypt(sessionKey, plaintext);

        ChatMessage secureMsg = ChatMessage.builder()
                .from("alice").to("bob").payload(encrypted).build();
        secureMsg.setType("MESSAGE");
        aliceSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(secureMsg)));

        // Verification: Bob receives and decrypts
        String receivedRaw = secureMessageReceived.get(5, TimeUnit.SECONDS);
        com.zerotrust.server.model.SignalMessage signalReceived = objectMapper.readValue(receivedRaw,
                com.zerotrust.server.model.SignalMessage.class);
        com.zerotrust.server.model.ChatMessage receivedMsg = (com.zerotrust.server.model.ChatMessage) signalReceived;

        // bob's key derivation
        byte[] bobSharedSecret = computeSharedSecret(bobEphKeys.getPrivate(),
                (X25519PublicKeyParameters) aliceEphKeys.getPublic());
        byte[] bobSessionKey = deriveSessionKey(bobSharedSecret, aliceNonce, nonceB);

        String decrypted = decrypt(bobSessionKey, (String) receivedMsg.getPayload());
        assertEquals(plaintext, decrypted);

        aliceSession.close();
        bobSession.close();
    }

    private AsymmetricCipherKeyPair generateEd25519Keys() {
        Ed25519KeyPairGenerator gen = new Ed25519KeyPairGenerator();
        gen.init(new Ed25519KeyGenerationParameters(new SecureRandom()));
        return gen.generateKeyPair();
    }

    private AsymmetricCipherKeyPair generateX25519Keys() {
        X25519KeyPairGenerator gen = new X25519KeyPairGenerator();
        gen.init(new X25519KeyGenerationParameters(new SecureRandom()));
        return gen.generateKeyPair();
    }

    private byte[] sign(org.bouncycastle.crypto.CipherParameters priv, byte[] data) {
        Ed25519Signer signer = new Ed25519Signer();
        signer.init(true, priv);
        signer.update(data, 0, data.length);
        return signer.generateSignature();
    }

    private byte[] computeSharedSecret(org.bouncycastle.crypto.CipherParameters priv,
            org.bouncycastle.crypto.CipherParameters pub) {
        X25519Agreement agreement = new X25519Agreement();
        agreement.init(priv);
        byte[] secret = new byte[agreement.getAgreementSize()];
        agreement.calculateAgreement(pub, secret, 0);
        return secret;
    }

    private byte[] deriveSessionKey(byte[] sharedSecret, byte[] nonceA, byte[] nonceB) {
        HKDFBytesGenerator hkdf = new HKDFBytesGenerator(new org.bouncycastle.crypto.digests.SHA256Digest());
        byte[] salt = new byte[nonceA.length + nonceB.length];
        System.arraycopy(nonceA, 0, salt, 0, nonceA.length);
        System.arraycopy(nonceB, 0, salt, nonceA.length, nonceB.length);

        hkdf.init(new HKDFParameters(sharedSecret, salt, "client-to-client-e2e-v1".getBytes(StandardCharsets.UTF_8)));
        byte[] okm = new byte[32];
        hkdf.generateBytes(okm, 0, 32);
        return okm;
    }

    private String encrypt(byte[] key, String plaintext) throws Exception {
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding", "BC");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(iv) + ":" + Base64.getEncoder().encodeToString(ciphertext);
    }

    private String decrypt(byte[] key, String payload) throws Exception {
        String[] parts = payload.split(":");
        byte[] iv = Base64.getDecoder().decode(parts[0]);
        byte[] ciphertext = Base64.getDecoder().decode(parts[1]);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding", "BC");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    }
}
