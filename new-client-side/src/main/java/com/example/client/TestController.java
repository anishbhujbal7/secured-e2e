package com.example.client;

import com.example.client.vault.VaultClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/test")
@RequiredArgsConstructor
@Slf4j
public class TestController {

    private final VaultClient vaultClient;

    /**
     * Triggers the full Vault attestation flow and returns the decrypted payload.
     * Access via: http://localhost:8081/api/test/attest
     */
    @GetMapping("/attest")
    public Map<String, Object> triggerAttestation() {
        log.info("Manual attestation trigger received.");
        try {
            String decryptedAttestation = vaultClient.requestAttestation("app.example.com");
            return Map.of(
                    "status", "SUCCESS",
                    "decryptedAttestation", decryptedAttestation,
                    "note", "This is the raw attestation payload verified by the client.");
        } catch (Exception e) {
            log.error("Manual attestation failed", e);
            return Map.of(
                    "status", "FAILED",
                    "error", e.getMessage());
        }
    }
}
