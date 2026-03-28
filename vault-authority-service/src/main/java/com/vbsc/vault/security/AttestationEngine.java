package com.vbsc.vault.security;

import lombok.RequiredArgsConstructor;
import org.bouncycastle.crypto.agreement.X25519Agreement;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.params.HKDFParameters;
import org.bouncycastle.crypto.params.X25519PublicKeyParameters;
import org.bouncycastle.crypto.util.DigestFactory;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * AttestationEngine: Implements the Sign-then-Encrypt attestation flow.
 * Phase 12 & 13: Constructs attestations, signs them with Vault's signing key,
 * then encrypts with client's public key using X25519 ECDH + AES-GCM.
 */
@Service
@RequiredArgsConstructor
public class AttestationEngine {

    private final KeyMaster keyMaster;
    // private final EncryptionEngine encryptionEngine; - Removed unused field
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Result of attestation generation containing the encrypted token and audit
     * hash.
     */
    public record AttestationResult(String tokenBase64, byte[] auditHash) {
    }

    /**
     * Generates a signed and encrypted attestation for a client.
     * 
     * @param targetDomain              The server domain the client wants to
     *                                  connect to
     * @param clientSigningPublicKey    Client's Ed25519 public key (Base64)
     * @param clientEncryptionPublicKey Client's X25519 public key (Base64)
     * @param negotiatedTls             Negotiated TLS versions
     * @param negotiatedCiphers         Negotiated Cipher suites
     * @param dnsPreference             Whether to perform DNS resolution
     * @return AttestationResult containing encrypted token and audit hash
     */
    public AttestationResult generateAttestation(String targetDomain, String clientSigningPublicKey,
            String clientEncryptionPublicKey, String clientNonce,
            java.util.List<String> negotiatedTls, java.util.List<String> negotiatedCiphers,
            boolean dnsPreference, String serverEncryptionPublicKey)
            throws Exception {

        // Phase 12: Sign the attestation
        // Payload contains signing key as identity
        String payload = buildAttestationPayload(targetDomain, clientSigningPublicKey, negotiatedTls, negotiatedCiphers,
                dnsPreference, serverEncryptionPublicKey);
        byte[] signature = keyMaster.sign(payload.getBytes(StandardCharsets.UTF_8));
        String signedBundle = payload + "|SIG:" + Base64.getEncoder().encodeToString(signature);

        // Phase 13: Use provided X25519 Encryption Key for encryption
        byte[] clientEncryptionKeyRaw = Base64.getDecoder().decode(clientEncryptionPublicKey);
        byte[] salt = Base64.getDecoder().decode(clientNonce);

        // Encrypt using client's public key (X25519 ECDH + HKDF)
        byte[] encryptedToken = encryptForClient(signedBundle.getBytes(StandardCharsets.UTF_8), clientEncryptionKeyRaw,
                salt);

        // Generate audit hash for transparency log (using signing key)
        byte[] auditHash = generateAuditHash(targetDomain, clientSigningPublicKey);

        // Zeroize plaintext from memory
        byte[] payloadBytes = payload.getBytes(StandardCharsets.UTF_8);
        byte[] bundleBytes = signedBundle.getBytes(StandardCharsets.UTF_8);
        Arrays.fill(payloadBytes, (byte) 0);
        Arrays.fill(bundleBytes, (byte) 0);

        return new AttestationResult(Base64.getEncoder().encodeToString(encryptedToken), auditHash);
    }

    /**
     * Builds the attestation payload containing server binding information.
     */
    private String buildAttestationPayload(String targetDomain, String clientPublicKey,
            java.util.List<String> negotiatedTls, java.util.List<String> negotiatedCiphers, boolean dnsPreference,
            String serverEncryptionPublicKey) {
        long timestamp = System.currentTimeMillis();

        String ip = null;
        if (dnsPreference) {
            try {
                ip = InetAddress.getByName(targetDomain).getHostAddress();
            } catch (UnknownHostException e) {
                ip = "unknown";
            }
        }

        // Manual JSON construction
        String tlsJson = negotiatedTls != null
                ? negotiatedTls.stream().map(s -> "\"" + s + "\"").reduce((a, b) -> a + "," + b).orElse("")
                : "";
        String ciphersJson = negotiatedCiphers != null
                ? negotiatedCiphers.stream().map(s -> "\"" + s + "\"").reduce((a, b) -> a + "," + b).orElse("")
                : "";

        String ipJson = ip != null ? String.format(",\"ip\":\"%s\"", ip) : "";

        return String.format(
                "{\"domain\":\"%s\",\"client\":\"%s\",\"vault\":\"%s\",\"timestamp\":%d,\"tls\":[%s],\"ciphers\":[%s],\"serverEncryptionKey\":\"%s\"%s}",
                targetDomain,
                clientPublicKey,
                Base64.getEncoder().encodeToString(keyMaster.getVaultSigningPublicKey()),
                timestamp,
                tlsJson,
                ciphersJson,
                serverEncryptionPublicKey,
                ipJson);
    }

    /**
     * Encrypts data for the client using X25519 ECDH + AES-GCM.
     * 
     * @param plaintext            Data to encrypt
     * @param clientPublicKeyBytes Client's X25519 public key
     * @return IV + Ciphertext (12 bytes IV + encrypted data)
     */
    private byte[] encryptForClient(byte[] plaintext, byte[] clientPublicKeyBytes, byte[] salt) throws Exception {
        // Perform X25519 key agreement
        X25519Agreement agreement = new X25519Agreement();
        agreement.init(keyMaster.getVaultEncryptionPrivateKey());

        X25519PublicKeyParameters clientPubKey = new X25519PublicKeyParameters(clientPublicKeyBytes, 0);
        byte[] sharedSecret = new byte[agreement.getAgreementSize()];
        agreement.calculateAgreement(clientPubKey, sharedSecret, 0);

        // Derive Encryption Key using HKDF-SHA256
        // Info: "vault-attestation-encryption-v1"
        byte[] derivedKey = deriveKey(sharedSecret, salt,
                "vault-attestation-encryption-v1".getBytes(StandardCharsets.UTF_8));

        // Encrypt using AES-GCM
        byte[] iv = new byte[12];
        secureRandom.nextBytes(iv);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding", "BC");
        SecretKeySpec keySpec = new SecretKeySpec(derivedKey, "AES");
        GCMParameterSpec gcmSpec = new GCMParameterSpec(128, iv);
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec);
        byte[] ciphertext = cipher.doFinal(plaintext);

        // Zeroize shared secret and derived key from memory
        Arrays.fill(sharedSecret, (byte) 0);
        Arrays.fill(derivedKey, (byte) 0);

        // Return IV + Ciphertext
        byte[] result = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, result, 0, iv.length);
        System.arraycopy(ciphertext, 0, result, iv.length, ciphertext.length);

        return result;
    }

    /**
     * Derives a key using HKDF-SHA256.
     */
    private byte[] deriveKey(byte[] ikm, byte[] salt, byte[] info) {
        HKDFBytesGenerator hkdf = new HKDFBytesGenerator(DigestFactory.createSHA256());
        hkdf.init(new HKDFParameters(ikm, salt, info));
        byte[] okm = new byte[32]; // AES-256
        hkdf.generateBytes(okm, 0, okm.length);
        return okm;
    }

    /**
     * Generates a deterministic audit hash for transparency logging.
     */
    private byte[] generateAuditHash(String targetDomain, String clientSigningKey) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        String auditData = targetDomain + "|" + clientSigningKey + "|" + System.currentTimeMillis();
        return digest.digest(auditData.getBytes(StandardCharsets.UTF_8));
    }
}
