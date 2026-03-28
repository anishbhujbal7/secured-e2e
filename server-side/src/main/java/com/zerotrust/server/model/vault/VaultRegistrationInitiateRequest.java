package com.zerotrust.server.model.vault;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

import lombok.experimental.SuperBuilder;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class VaultRegistrationInitiateRequest {
    private String domain;
    private String serverSigningPublicKey;
    private String serverEncryptionPublicKey;
    private String policy;
    private Long expiresAt;
    private List<String> supportedTlsVersions;
    private List<String> supportedCipherSuites;
}
