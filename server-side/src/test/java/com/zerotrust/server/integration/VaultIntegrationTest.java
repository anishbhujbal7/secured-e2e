package com.zerotrust.server.integration;

import com.zerotrust.server.model.VaultComplaintRequest;
import com.zerotrust.server.model.VaultRegistrationRequest;
import com.zerotrust.server.model.VaultRegistrationResponse;
import com.zerotrust.server.repository.VaultComplaintRepository;
import com.zerotrust.server.service.VaultComplaintService;
import com.zerotrust.server.service.VaultRegistrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for Phases 6-10: Vault Integration & Registration
 * 
 * Tests:
 * - MockVault endpoints
 * - Vault registration flow
 * - Complaint handling
 * - End-to-end Vault communication
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class VaultIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private VaultRegistrationService vaultRegistrationService;

    @Autowired
    private VaultComplaintService vaultComplaintService;

    @Autowired
    private VaultComplaintRepository vaultComplaintRepository;

    @Test
    void testMockVaultRegistrationEndpoint() {
        VaultRegistrationRequest request = VaultRegistrationRequest.builder()
                .serverDomain("test-server")
                .tlsEndpoints(Arrays.asList(
                        VaultRegistrationRequest.TlsEndpoint.builder()
                                .port(8443)
                                .tlsVersion("TLSv1.2")
                                .cipherSuites(Arrays.asList("TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384"))
                                .spkiPin("sha256/testpin123")
                                .build()))
                .build();

        ResponseEntity<VaultRegistrationResponse> response = restTemplate.postForEntity(
                "/vault/register",
                request,
                VaultRegistrationResponse.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertNotNull(response.getBody().getBindingId());
        assertEquals("SUCCESS", response.getBody().getStatus());
    }

    @Test
    void testMockVaultComplaintEndpoint() {
        VaultComplaintRequest request = VaultComplaintRequest.builder()
                .clientId("test-client")
                .requestedTlsVersion("TLSv1.3")
                .requestedCiphers(Arrays.asList("TLS_AES_256_GCM_SHA384"))
                .reason("Client requires TLS 1.3")
                .timestamp(LocalDateTime.now())
                .build();

        ResponseEntity<String> response = restTemplate.postForEntity(
                "/vault/complaint",
                request,
                String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void testVaultComplaintServicePersistence() {
        VaultComplaintRequest request = VaultComplaintRequest.builder()
                .clientId("persistence-test-client")
                .requestedTlsVersion("TLSv1.3")
                .requestedCiphers(Arrays.asList("TLS_AES_256_GCM_SHA384"))
                .reason("Test complaint")
                .timestamp(LocalDateTime.now())
                .build();

        long countBefore = vaultComplaintRepository.count();
        vaultComplaintService.processComplaint(request);
        long countAfter = vaultComplaintRepository.count();

        assertEquals(countBefore + 1, countAfter);

        // Cleanup
        vaultComplaintRepository.deleteAll();
    }

    @Test
    void testVaultRegistrationStatus() {
        // The service should have registered on startup
        boolean isRegistered = vaultRegistrationService.isRegistered();

        // In test mode with MockVault, this should be true
        assertTrue(isRegistered);
    }
}
