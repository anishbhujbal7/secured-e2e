package com.zerotrust.server.mock;

import com.zerotrust.server.model.VaultComplaintRequest;
import com.zerotrust.server.model.VaultRegistrationRequest;
import com.zerotrust.server.model.VaultRegistrationResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MockVault Controller - Development Only
 * 
 * Simulates Vault endpoints for local development.
 * In production, these endpoints would be provided by an actual Vault instance.
 * 
 * Enabled when app.vault.mock-mode=true in application.yml
 */
@Slf4j
@RestController
@RequestMapping("/vault")
@ConditionalOnProperty(name = "app.vault.mock-mode", havingValue = "true")
public class MockVaultController {

    private final Map<String, VaultRegistrationResponse> bindings = new ConcurrentHashMap<>();
    private final Map<String, VaultComplaintRequest> complaints = new ConcurrentHashMap<>();

    /**
     * Mock endpoint for server registration.
     * 
     * POST /vault/register
     */
    @PostMapping("/register")
    public ResponseEntity<VaultRegistrationResponse> registerServer(
            @RequestBody VaultRegistrationRequest request) {

        log.info("MockVault: Received registration request from server: {}", request.getServerDomain());
        log.info("MockVault: TLS Endpoints: {}", request.getTlsEndpoints().size());

        for (VaultRegistrationRequest.TlsEndpoint endpoint : request.getTlsEndpoints()) {
            log.info("  - Port {}: {} with {} cipher suites, SPKI: {}",
                    endpoint.getPort(),
                    endpoint.getTlsVersion(),
                    endpoint.getCipherSuites().size(),
                    endpoint.getSpkiPin());
        }

        // Generate mock signed binding
        String bindingId = UUID.randomUUID().toString();
        String signedBinding = generateMockBinding(request, bindingId);

        VaultRegistrationResponse response = VaultRegistrationResponse.builder()
                .bindingId(bindingId)
                .signedBinding(signedBinding)
                .expiresAt(LocalDateTime.now().plusDays(30))
                .status("SUCCESS")
                .message("Server registered successfully in MockVault")
                .build();

        bindings.put(bindingId, response);

        log.info("MockVault: Registration successful. Binding ID: {}", bindingId);

        return ResponseEntity.ok(response);
    }

    /**
     * Mock endpoint for receiving complaints.
     * 
     * POST /vault/complaint
     */
    @PostMapping("/complaint")
    public ResponseEntity<Map<String, String>> receiveComplaint(
            @RequestBody VaultComplaintRequest request) {

        log.warn("MockVault: Received complaint from client: {}", request.getClientId());
        log.warn("  Requested TLS: {}", request.getRequestedTlsVersion());
        log.warn("  Requested Ciphers: {}", request.getRequestedCiphers());
        log.warn("  Reason: {}", request.getReason());

        String complaintId = UUID.randomUUID().toString();
        complaints.put(complaintId, request);

        return ResponseEntity.ok(Map.of(
                "complaint_id", complaintId,
                "status", "RECEIVED",
                "message", "Complaint logged successfully"));
    }

    /**
     * Mock endpoint to retrieve a binding (for testing).
     * 
     * GET /vault/binding/{bindingId}
     */
    @GetMapping("/binding/{bindingId}")
    public ResponseEntity<VaultRegistrationResponse> getBinding(@PathVariable String bindingId) {
        VaultRegistrationResponse binding = bindings.get(bindingId);

        if (binding == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(binding);
    }

    /**
     * Mock endpoint to list all complaints (for testing).
     * 
     * GET /vault/complaints
     */
    @GetMapping("/complaints")
    public ResponseEntity<Map<String, VaultComplaintRequest>> getAllComplaints() {
        return ResponseEntity.ok(complaints);
    }

    /**
     * Generates a mock signed binding (simplified JWT-like structure).
     * In production, this would be a properly signed JWT from Vault.
     */
    private String generateMockBinding(VaultRegistrationRequest request, String bindingId) {
        // Simplified mock binding - in production this would be a signed JWT
        return String.format(
                "MOCK_BINDING{id=%s,server=%s,endpoints=%d,issued=%s}",
                bindingId,
                request.getServerDomain(),
                request.getTlsEndpoints().size(),
                LocalDateTime.now());
    }
}
