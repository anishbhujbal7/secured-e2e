package com.vbsc.vault.dto;

import lombok.Data;

public class ClientAttestation {

    @Data
    public static class AttestationRequest {
        private String clientNonce; // Client-generated, unpredictable, single-use random value (Base64)
        private String targetDomain;
        private String clientSigningPublicKey; // Ed25519 Public Key
        private String clientEncryptionPublicKey; // X25519 Public Key
        private long timestamp; // Timestamp to enforce window validity
        private String signature; // Base64 signature

        // Capabilities
        private java.util.List<String> tlsVersions;
        private java.util.List<String> cipherSuites;
        private Boolean dnsPreference; // true: vault performs DNS resolution, false: no IP in bindings
    }

    @Data
    public static class AttestationResponse {
        private String attestation; // Signed and Encrypted attestation data (Base64)
        private String vaultIdentity; // Vault's signing public key (Base64 Ed25519)

        // Server Metadata Response
        // These fields are encrypted inside the 'attestation' blob - do not expose
        // clearerxt
    }
}
