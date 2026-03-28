package com.vbsc.vault.integration;

import com.vbsc.vault.controller.VaultIdentityController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class VaultIdentityIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    public void testGetVaultIdentity() {
        ResponseEntity<VaultIdentityController.VaultIdentityResponse> response = restTemplate
                .getForEntity("/vault/identity", VaultIdentityController.VaultIdentityResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();

        String signingKey = response.getBody().getVaultSigningPublicKey();
        String encryptionKey = response.getBody().getVaultEncryptionPublicKey();

        assertThat(signingKey).isNotNull();
        assertThat(encryptionKey).isNotNull();

        // Verify they are valid Base64 strings
        try {
            Base64.getDecoder().decode(signingKey);
            Base64.getDecoder().decode(encryptionKey);
        } catch (IllegalArgumentException e) {
            throw new AssertionError("One of the keys in the response is not a valid Base64 string");
        }
    }
}
