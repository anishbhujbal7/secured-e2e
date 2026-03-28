package com.zerotrust.server.service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator;
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Manages the server's cryptographic identity (Ed25519).
 * In a real-world scenario, keys would be loaded from a KeyStore or HSM.
 * For this phase, we generate them in-memory.
 */
@Slf4j
@Service
public class ServerSecurityService {

    private Ed25519PrivateKeyParameters privateKey;
    private Ed25519PublicKeyParameters publicKey;
    private String publicKeyBase64;

    private org.bouncycastle.crypto.params.X25519PrivateKeyParameters encryptionPrivateKey;
    private org.bouncycastle.crypto.params.X25519PublicKeyParameters encryptionPublicKey;
    private String encryptionPublicKeyBase64;

    @PostConstruct
    public void init() {
        log.info("Initializing Server Security Identity (Ed25519 & X25519)");
        SecureRandom random = new SecureRandom();

        // 1. Ed25519 for Signing
        Ed25519KeyPairGenerator signGenerator = new Ed25519KeyPairGenerator();
        signGenerator.init(new Ed25519KeyGenerationParameters(random));
        AsymmetricCipherKeyPair signPair = signGenerator.generateKeyPair();

        this.privateKey = (Ed25519PrivateKeyParameters) signPair.getPrivate();
        this.publicKey = (Ed25519PublicKeyParameters) signPair.getPublic();
        this.publicKeyBase64 = Base64.getEncoder().encodeToString(publicKey.getEncoded());

        // 2. X25519 for Encryption (Handshake)
        org.bouncycastle.crypto.generators.X25519KeyPairGenerator encGenerator = new org.bouncycastle.crypto.generators.X25519KeyPairGenerator();
        encGenerator.init(new org.bouncycastle.crypto.params.X25519KeyGenerationParameters(random));
        AsymmetricCipherKeyPair encPair = encGenerator.generateKeyPair();

        this.encryptionPrivateKey = (org.bouncycastle.crypto.params.X25519PrivateKeyParameters) encPair.getPrivate();
        this.encryptionPublicKey = (org.bouncycastle.crypto.params.X25519PublicKeyParameters) encPair.getPublic();
        this.encryptionPublicKeyBase64 = Base64.getEncoder().encodeToString(encryptionPublicKey.getEncoded());

        log.info("Server Signing Key (Ed25519): {}", publicKeyBase64);
        log.info("Server Encryption Key (X25519): {}", encryptionPublicKeyBase64);
    }

    public String getSigningPublicKeyBase64() {
        return publicKeyBase64;
    }

    public String getEncryptionPublicKeyBase64() {
        return encryptionPublicKeyBase64;
    }

    public String sign(String message) {
        byte[] messageBytes = message.getBytes(StandardCharsets.UTF_8);
        Ed25519Signer signer = new Ed25519Signer();
        signer.init(true, privateKey);
        signer.update(messageBytes, 0, messageBytes.length);
        byte[] signature = signer.generateSignature();
        return Base64.getEncoder().encodeToString(signature);
    }
}
