package com.vbsc.vault.controller;

import com.vbsc.vault.security.KeyMaster;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Base64;

/**
 * VaultIdentityController: Provides public identity information for the Vault.
 */
@RestController
@RequestMapping("/vault")
@RequiredArgsConstructor
public class VaultIdentityController {

    private final KeyMaster keyMaster;

    @Data
    public static class VaultIdentityResponse {
        private String vaultSigningPublicKey;
        private String vaultEncryptionPublicKey;
    }

    /**
     * GET /vault/identity
     * Returns the Vault's signing (Ed25519) and encryption (X25519) public keys.
     */
    @GetMapping("/identity")
    public ResponseEntity<VaultIdentityResponse> getIdentity() {
        VaultIdentityResponse response = new VaultIdentityResponse();

        byte[] signingKey = keyMaster.getVaultSigningPublicKey();
        byte[] encryptionKey = keyMaster.getVaultEncryptionPublicKey();

        response.setVaultSigningPublicKey(Base64.getEncoder().encodeToString(signingKey));
        response.setVaultEncryptionPublicKey(Base64.getEncoder().encodeToString(encryptionKey));

        return ResponseEntity.ok(response);
    }
}
