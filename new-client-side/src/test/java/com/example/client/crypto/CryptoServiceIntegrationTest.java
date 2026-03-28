package com.example.client.crypto;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
public class CryptoServiceIntegrationTest {

    @Autowired
    private CryptoService cryptoService;

    @Test
    public void testFullCryptoFlow() throws Exception {
        // 1. Ed25519 Sign/Verify
        KeyPair edPair = cryptoService.generateEd25519KeyPair();
        byte[] data = "Hello Zero-Trust".getBytes(StandardCharsets.UTF_8);
        byte[] signature = cryptoService.sign(data, edPair.getPrivate());
        assertTrue(cryptoService.verify(data, signature, edPair.getPublic()));

        // 2. X25519 ECDH + HKDF + AES-GCM
        KeyPair aliceX = cryptoService.generateX25519KeyPair();
        KeyPair bobX = cryptoService.generateX25519KeyPair();

        byte[] aliceShared = cryptoService.generateX25519SharedSecret(aliceX.getPrivate(), bobX.getPublic());
        byte[] bobShared = cryptoService.generateX25519SharedSecret(bobX.getPrivate(), aliceX.getPublic());
        assertArrayEquals(aliceShared, bobShared);

        byte[] salt = "nonce-salt".getBytes(StandardCharsets.UTF_8);
        byte[] aliceKey = cryptoService.deriveKey(aliceShared, salt, "test-info");
        byte[] bobKey = cryptoService.deriveKey(bobShared, salt, "test-info");
        assertArrayEquals(aliceKey, bobKey);

        byte[] plaintext = "Secret Message".getBytes(StandardCharsets.UTF_8);
        byte[] ciphertext = cryptoService.encryptAESGCM(plaintext, aliceKey);
        byte[] decrypted = cryptoService.decryptAESGCM(ciphertext, bobKey);
        assertArrayEquals(plaintext, decrypted);
    }
}
