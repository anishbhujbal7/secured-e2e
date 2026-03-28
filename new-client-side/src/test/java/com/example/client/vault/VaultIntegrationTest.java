package com.example.client.vault;

import com.example.client.db.IdentityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
public class VaultIntegrationTest {

    @Autowired
    private VaultClient vaultClient;

    @Autowired
    private IdentityService identityService;

    /**
     * This test verifies the full attestation flow.
     * Ensure the Vault is running at the URL specified in
     * application-test.properties or application.properties.
     */
    @Test
    public void testVaultAttestationFlow() {
        try {
            // 1. Ensure Client Identity exists
            assertNotNull(identityService.getIdentity(), "Client identity must be initialized");

            // 2. Trigger Attestation
            // This method internally:
            // - Fetches Vault identity (GET /vault/identity)
            // - Signs the request (Ed25519)
            // - Derives session key (X25519 ECDH)
            // - Decrypts attestation blob (AES-GCM)
            // - Verifies Vault signature
            String attestationJson = vaultClient.requestAttestation("test.example.com");

            // 3. Verify results
            assertNotNull(attestationJson, "Attestation JSON should not be null");
            assertTrue(attestationJson.contains("domain"), "Response should be a valid attestation payload");

            System.out.println("Attestation successfully retrieved and verified: " + attestationJson);

        } catch (Exception e) {
            fail("Vault interaction failed: " + e.getMessage());
        }
    }
}
