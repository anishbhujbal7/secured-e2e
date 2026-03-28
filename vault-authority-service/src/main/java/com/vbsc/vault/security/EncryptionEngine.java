package com.vbsc.vault.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// import java.math.BigInteger; - Removed unused import

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * EncryptionEngine: Handles blind indexing (hashing) and at-rest encryption for
 * sensitive fields.
 */
@Service
@RequiredArgsConstructor
public class EncryptionEngine {

    private final KeyMaster keyMaster;

    /**
     * Generates a deterministic SHA-256 hash for blind indexing.
     * Use this for fields that need to be searchable (like domains) without
     * decrypting.
     */
    public byte[] hashForIndexing(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not found", e);
        }
    }

    /**
     * Encrypts a string value for storage.
     */
    public byte[] encryptField(String value) throws Exception {
        if (value == null)
            return null;
        return keyMaster.encryptAtRest(value.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Decrypts a stored byte array back to a string.
     */
    public String decryptField(byte[] encryptedData) throws Exception {
        if (encryptedData == null)
            return null;
        byte[] plaintext = keyMaster.decryptAtRest(encryptedData);
        return new String(plaintext, StandardCharsets.UTF_8);
    }

    /**
     * Encrypts a byte array field (e.g., public keys).
     */
    public byte[] encryptField(byte[] value) throws Exception {
        if (value == null)
            return null;
        return keyMaster.encryptAtRest(value);
    }

    /**
     * Decrypts a stored byte array.
     */
    public byte[] decryptBytesField(byte[] encryptedData) throws Exception {
        if (encryptedData == null)
            return null;
        return keyMaster.decryptAtRest(encryptedData);
    }

    /**
     * Verifies an Ed25519 signature.
     */
    public boolean verifySignature(byte[] publicKey, byte[] data, byte[] signature) {
        try {
            org.bouncycastle.crypto.params.Ed25519PublicKeyParameters pubKeyParams = new org.bouncycastle.crypto.params.Ed25519PublicKeyParameters(
                    publicKey, 0);
            org.bouncycastle.crypto.signers.Ed25519Signer signer = new org.bouncycastle.crypto.signers.Ed25519Signer();
            signer.init(false, pubKeyParams);
            signer.update(data, 0, data.length);
            return signer.verifySignature(signature);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Calculates a SHA-256 hash of the binding data for secure state validation.
     * Binding = domain + serverSigningPublicKey + serverEncryptionPublicKey +
     * policy + expiresAt + supportedTlsVersions + supportedCipherSuites
     */
    public String calculateBindingHash(String domain, String serverSigningPublicKey, String serverEncryptionPublicKey,
            String policy, long expiresAt, java.util.List<String> tlsVersions, java.util.List<String> cipherSuites) {
        try {
            // Sort lists for deterministic hashing
            java.util.ArrayList<String> sortedTls = tlsVersions != null ? new java.util.ArrayList<>(tlsVersions)
                    : new java.util.ArrayList<>();
            java.util.Collections.sort(sortedTls);

            java.util.ArrayList<String> sortedCiphers = cipherSuites != null ? new java.util.ArrayList<>(cipherSuites)
                    : new java.util.ArrayList<>();
            java.util.Collections.sort(sortedCiphers);

            // Format: domain|signingPubKey|encryptionPubKey|policy|expiry|tls|ciphers
            String rawBinding = String.format("%s|%s|%s|%s|%d|%s|%s",
                    domain,
                    serverSigningPublicKey,
                    serverEncryptionPublicKey,
                    policy != null ? policy : "null",
                    expiresAt,
                    sortedTls.toString(),
                    sortedCiphers.toString());

            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawBinding.getBytes(StandardCharsets.UTF_8));
            return java.util.Base64.getEncoder().encodeToString(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not found", e);
        }
    }

    /**
     * Note: Legacy convertEd25519ToX25519 has been removed in favor of explicit
     * independent key identity. Clients/Servers must now provide both Ed25519
     * (Signing) and X25519 (Encryption) public keys.
     */
}
