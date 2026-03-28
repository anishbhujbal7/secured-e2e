package com.zerotrust.server.service;

import com.zerotrust.server.model.vault.VaultRegistrationInitiateRequest;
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
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mock Vault Authority implementation for registration protocol.
 * 
 * Cryptographic logic follows the Vault Server API Specification:
 * - Ed25519 for signing/verification
 * - Binding Hash using SHA-256 and Java ArrayList.toString() formatting
 * - Message = nonce + bindingHash
 */
@Slf4j
@Service
public class MockVaultAuthority {

    private Ed25519PrivateKeyParameters privateKey;
    private Ed25519PublicKeyParameters publicKey;
    private String vaultIdentityBase64;

    private final Map<String, String> nonceStore = new ConcurrentHashMap<>(); // nonce -> bindingHash
    private final Set<String> registeredDomains = Collections.newSetFromMap(new ConcurrentHashMap<>());

    @PostConstruct
    public void init() {
        log.info("Initializing Mock Vault Authority with Ed25519 keypair");
        Ed25519KeyPairGenerator generator = new Ed25519KeyPairGenerator();
        generator.init(new Ed25519KeyGenerationParameters(new SecureRandom()));
        AsymmetricCipherKeyPair keyPair = generator.generateKeyPair();

        this.privateKey = (Ed25519PrivateKeyParameters) keyPair.getPrivate();
        this.publicKey = (Ed25519PublicKeyParameters) keyPair.getPublic();
        this.vaultIdentityBase64 = Base64.getEncoder().encodeToString(publicKey.getEncoded());

        log.info("Mock Vault Identity (Public Key): {}", vaultIdentityBase64);
    }

    public String getVaultIdentity() {
        return vaultIdentityBase64;
    }

    public String generateNonce(String domain, String bindingHash) {
        String nonce = UUID.randomUUID().toString();
        nonceStore.put(nonce, bindingHash);
        log.info("Generated nonce {} for domain {}", nonce, domain);
        return nonce;
    }

    public boolean verifyRegistration(String nonce, String signatureBase64, VaultRegistrationInitiateRequest request) {
        String expectedBindingHash = calculateBindingHash(request);

        // 1. Validate nonce exists and matches binding hash
        String storedBindingHash = nonceStore.remove(nonce);
        if (storedBindingHash == null) {
            log.error("Nonce {} not found or already used", nonce);
            return false;
        }

        if (!storedBindingHash.equals(expectedBindingHash)) {
            log.error("Binding hash mismatch! Stored: {}, Computed: {}", storedBindingHash, expectedBindingHash);
            return false;
        }

        // 2. Verify signature
        try {
            byte[] signature = Base64.getDecoder().decode(signatureBase64);
            byte[] serverPubKeyBytes = Base64.getDecoder().decode(request.getServerSigningPublicKey());
            Ed25519PublicKeyParameters serverPubKey = new Ed25519PublicKeyParameters(serverPubKeyBytes, 0);

            String message = nonce + expectedBindingHash;
            byte[] messageBytes = message.getBytes(StandardCharsets.UTF_8);

            Ed25519Signer verifier = new Ed25519Signer();
            verifier.init(false, serverPubKey);
            verifier.update(messageBytes, 0, messageBytes.length);

            boolean isValid = verifier.verifySignature(signature);
            if (isValid) {
                registeredDomains.add(request.getDomain());
                log.info("Registration successful for domain: {}", request.getDomain());
            } else {
                log.error("Signature verification failed for domain: {}", request.getDomain());
            }
            return isValid;
        } catch (Exception e) {
            log.error("Error during signature verification: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Calculates the "Binding Hash" according to spec:
     * 1. Sort lists alphabetically.
     * 2. Construct raw string:
     * domain|signingPubKey|encryptionPubKey|policy|expiresAt|tlsVersions|cipherSuites
     * 3. tlsVersions and cipherSuites use Java ArrayList.toString() formatting.
     * 4. SHA-256 hash.
     * 5. Base64 encode.
     */
    public String calculateBindingHash(VaultRegistrationInitiateRequest request) {
        List<String> tlsVersions = new ArrayList<>(request.getSupportedTlsVersions());
        List<String> cipherSuites = new ArrayList<>(request.getSupportedCipherSuites());

        Collections.sort(tlsVersions);
        Collections.sort(cipherSuites);

        String raw = String.join("|",
                request.getDomain(),
                request.getServerSigningPublicKey(),
                request.getServerEncryptionPublicKey(),
                request.getPolicy(),
                String.valueOf(request.getExpiresAt()),
                tlsVersions.toString(),
                cipherSuites.toString());

        log.debug("Raw binding string: {}", raw);

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    public boolean isDomainRegistered(String domain) {
        return registeredDomains.contains(domain);
    }
}
