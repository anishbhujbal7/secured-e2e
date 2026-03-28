package com.vbsc.vault.dto;

import lombok.Data;

public class ServerRegistration {

    @Data
    public static class InitiateRequest {
        private String domain;
        private String serverSigningPublicKey; // Base64 encoded Ed25519 public key
        private String serverEncryptionPublicKey; // Base64 encoded X25519 public key

        // Binding Fields (Required for Hash Generation)
        private String policy; // Server-defined policy
        private long expiresAt;
        private java.util.List<String> supportedTlsVersions;
        private java.util.List<String> supportedCipherSuites;
    }

    @Data
    public static class InitiateResponse {
        private String nonce;
        private String vaultIdentity;
    }

    @Data
    public static class CompleteRequest {
        private String nonce;
        private String domain;
        private String serverSigningPublicKey; // Base64
        private String serverEncryptionPublicKey; // Base64
        private String signature; // Base64 signature of (nonce + hash(binding))

        // Binding Fields (Must match InitiateRequest exactly)
        private String policy;
        private long expiresAt;
        private java.util.List<String> supportedTlsVersions;
        private java.util.List<String> supportedCipherSuites;
    }
}
