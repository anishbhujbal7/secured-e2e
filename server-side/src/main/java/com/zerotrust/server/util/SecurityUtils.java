package com.zerotrust.server.util;

import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.io.InputStream;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Base64;

/**
 * Security utilities for cryptographic operations.
 * 
 * Primary responsibility: Calculate SPKI (Subject Public Key Info) pins
 * for TLS certificates. These pins are sent to Vault during registration
 * to establish server identity binding.
 */
@Slf4j
public class SecurityUtils {

    /**
     * Calculates the SHA-256 SPKI pin for a certificate in a keystore.
     * 
     * The SPKI pin is calculated as:
     * 1. Extract the public key from the certificate
     * 2. Encode the public key in SubjectPublicKeyInfo (SPKI) format
     * 3. Calculate SHA-256 hash of the SPKI bytes
     * 4. Base64 encode the hash
     * 
     * This is the same format used by HTTP Public Key Pinning (HPKP).
     * 
     * @param resourceLoader   Spring ResourceLoader to load keystore
     * @param keystorePath     Path to the keystore (supports classpath: prefix)
     * @param keystorePassword Keystore password
     * @param keyAlias         Alias of the key in the keystore
     * @return Base64-encoded SHA-256 SPKI pin
     * @throws Exception if certificate cannot be loaded or pin cannot be calculated
     */
    public static String calculateSpkiPin(ResourceLoader resourceLoader,
            String keystorePath,
            String keystorePassword,
            String keyAlias) throws Exception {

        log.debug("Calculating SPKI pin for keystore: {}, alias: {}", keystorePath, keyAlias);

        // Load keystore
        KeyStore keyStore = KeyStore.getInstance("JKS");
        Resource resource = resourceLoader.getResource(keystorePath);

        try (InputStream is = resource.getInputStream()) {
            keyStore.load(is, keystorePassword.toCharArray());
        }

        // Get certificate
        Certificate certificate = keyStore.getCertificate(keyAlias);
        if (certificate == null) {
            throw new IllegalArgumentException("Certificate not found for alias: " + keyAlias);
        }

        if (!(certificate instanceof X509Certificate)) {
            throw new IllegalArgumentException("Certificate is not X.509 format");
        }

        X509Certificate x509Cert = (X509Certificate) certificate;
        PublicKey publicKey = x509Cert.getPublicKey();

        // Encode public key in SPKI format using BouncyCastle
        SubjectPublicKeyInfo spki = SubjectPublicKeyInfo.getInstance(publicKey.getEncoded());
        byte[] spkiBytes = spki.getEncoded();

        // Calculate SHA-256 hash
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(spkiBytes);

        // Base64 encode
        String pin = Base64.getEncoder().encodeToString(hash);

        log.info("SPKI pin calculated for {}: sha256/{}", keyAlias, pin);

        return "sha256/" + pin;
    }

    /**
     * Extracts certificate details for logging/debugging.
     */
    public static String getCertificateInfo(ResourceLoader resourceLoader,
            String keystorePath,
            String keystorePassword,
            String keyAlias) throws Exception {

        KeyStore keyStore = KeyStore.getInstance("JKS");
        Resource resource = resourceLoader.getResource(keystorePath);

        try (InputStream is = resource.getInputStream()) {
            keyStore.load(is, keystorePassword.toCharArray());
        }

        Certificate certificate = keyStore.getCertificate(keyAlias);
        if (certificate instanceof X509Certificate) {
            X509Certificate x509 = (X509Certificate) certificate;
            return String.format("Subject: %s, Issuer: %s, Valid: %s to %s",
                    x509.getSubjectX500Principal(),
                    x509.getIssuerX500Principal(),
                    x509.getNotBefore(),
                    x509.getNotAfter());
        }

        return "Unknown certificate type";
    }

    /**
     * Validates that a keystore can be loaded and contains the specified alias.
     */
    public static boolean validateKeystore(ResourceLoader resourceLoader,
            String keystorePath,
            String keystorePassword,
            String keyAlias) {
        try {
            KeyStore keyStore = KeyStore.getInstance("JKS");
            Resource resource = resourceLoader.getResource(keystorePath);

            try (InputStream is = resource.getInputStream()) {
                keyStore.load(is, keystorePassword.toCharArray());
            }

            return keyStore.containsAlias(keyAlias);
        } catch (Exception e) {
            log.error("Keystore validation failed: {}", e.getMessage());
            return false;
        }
    }
}
