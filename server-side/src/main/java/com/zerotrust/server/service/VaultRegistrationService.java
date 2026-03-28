package com.zerotrust.server.service;

import com.zerotrust.server.config.TlsProperties;
import com.zerotrust.server.config.TlsConfig.TlsEndpointInfo;
import com.zerotrust.server.model.VaultRegistrationResponse;
import com.zerotrust.server.model.vault.VaultRegistrationCompleteRequest;
import com.zerotrust.server.model.vault.VaultRegistrationInitiateRequest;
import com.zerotrust.server.model.vault.VaultRegistrationInitiateResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service responsible for registering the server with Vault.
 * Uses the two-phase Challenge-Response protocol.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VaultRegistrationService {

    private final TlsEndpointInfo tlsEndpointInfo;
    private final ResourceLoader resourceLoader;
    private final RestTemplate restTemplate;
    private final AuditService auditService;
    private final ServerSecurityService serverSecurityService;
    private final MockVaultAuthority mockVaultAuthority;

    @Value("${app.server.domain}")
    private String serverDomain;

    @Value("${app.vault.url}")
    private String vaultUrl;

    @Value("${app.vault.mock-mode:false}")
    private boolean mockMode;

    private VaultRegistrationResponse currentBinding;

    @EventListener(ApplicationReadyEvent.class)
    public void registerWithVault() {
        try {
            log.info("=".repeat(60));
            log.info("Starting Vault Protocol-Correct Registration");
            log.info("=".repeat(60));

            // Phase 1: Initiate
            VaultRegistrationInitiateRequest initiateRequest = buildInitiateRequest();
            VaultRegistrationInitiateResponse initiateResponse = sendInitiateRequest(initiateRequest);

            log.info("Phase 1 Complete: Nonce received from Vault");

            // Phase 2: Complete
            String bindingHash = calculateBindingHash(initiateRequest);
            String signature = serverSecurityService.sign(initiateResponse.getNonce() + bindingHash);

            completeRegistration(initiateRequest, initiateResponse.getNonce(), signature);

            this.currentBinding = VaultRegistrationResponse.builder()
                    .status("SUCCESS")
                    .bindingId("reg-" + System.currentTimeMillis())
                    .expiresAt(LocalDateTime.now().plusYears(1))
                    .message("Registration successful")
                    .build();

            log.info("Vault Registration Successful!");
            log.info("=".repeat(60));
            auditService.logVaultRegistrationSuccess(currentBinding.getBindingId());

        } catch (Exception e) {
            log.error("Failed to register with Vault: {}", e.getMessage(), e);
            auditService.logVaultRegistrationFailure(e.getMessage());
            log.warn("Server will continue without Vault binding.");
        }
    }

    private VaultRegistrationInitiateRequest buildInitiateRequest() {
        List<String> tlsVersions = tlsEndpointInfo.getTlsProperties().getEndpoints().stream()
                .map(TlsProperties.TlsEndpoint::getVersion)
                .distinct()
                .collect(Collectors.toList());

        List<String> cipherSuites = tlsEndpointInfo.getTlsProperties().getEndpoints().stream()
                .flatMap(e -> e.getCiphers().stream())
                .distinct()
                .collect(Collectors.toList());

        return VaultRegistrationInitiateRequest.builder()
                .domain(serverDomain)
                .serverSigningPublicKey(serverSecurityService.getSigningPublicKeyBase64())
                .serverEncryptionPublicKey(serverSecurityService.getEncryptionPublicKeyBase64())
                .policy("null")
                .expiresAt(System.currentTimeMillis() + 31536000000L)
                .supportedTlsVersions(tlsVersions)
                .supportedCipherSuites(cipherSuites)
                .build();
    }

    private VaultRegistrationInitiateResponse sendInitiateRequest(VaultRegistrationInitiateRequest request) {
        if (mockMode) {
            log.info("Mock Mode: Direct call to MockVaultAuthority (Initiate)");
            String bindingHash = mockVaultAuthority.calculateBindingHash(request);
            String nonce = mockVaultAuthority.generateNonce(request.getDomain(), bindingHash);
            return VaultRegistrationInitiateResponse.builder()
                    .nonce(nonce)
                    .vaultIdentity(mockVaultAuthority.getVaultIdentity())
                    .build();
        }

        String url = vaultUrl + "/server/register/initiate";
        log.info("Sending Initiate request to: {}", url);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<VaultRegistrationInitiateRequest> entity = new HttpEntity<>(request, headers);
        ResponseEntity<VaultRegistrationInitiateResponse> response = restTemplate.postForEntity(url, entity,
                VaultRegistrationInitiateResponse.class);

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new RuntimeException("Vault Initiate phase failed: " + response.getStatusCode());
        }

        return response.getBody();
    }

    private void completeRegistration(VaultRegistrationInitiateRequest initiateRequest, String nonce,
            String signature) {
        if (mockMode) {
            log.info("Mock Mode: Direct call to MockVaultAuthority (Complete)");
            boolean success = mockVaultAuthority.verifyRegistration(nonce, signature, initiateRequest);
            if (!success) {
                throw new RuntimeException("Vault Complete phase failed in Mock Mode");
            }
            return;
        }

        String url = vaultUrl + "/server/register/complete";
        log.info("Sending Complete request to: {}", url);

        VaultRegistrationCompleteRequest completeRequest = VaultRegistrationCompleteRequest.builder()
                .domain(initiateRequest.getDomain())
                .serverSigningPublicKey(initiateRequest.getServerSigningPublicKey())
                .serverEncryptionPublicKey(initiateRequest.getServerEncryptionPublicKey())
                .policy(initiateRequest.getPolicy())
                .expiresAt(initiateRequest.getExpiresAt())
                .supportedTlsVersions(initiateRequest.getSupportedTlsVersions())
                .supportedCipherSuites(initiateRequest.getSupportedCipherSuites())
                .nonce(nonce)
                .signature(signature)
                .build();

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<VaultRegistrationCompleteRequest> entity = new HttpEntity<>(completeRequest, headers);
        ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new RuntimeException("Vault Complete phase failed: " + response.getStatusCode());
        }
    }

    private String calculateBindingHash(VaultRegistrationInitiateRequest request) {
        List<String> tlsVersions = new ArrayList<>(request.getSupportedTlsVersions());
        List<String> cipherSuites = new ArrayList<>(request.getSupportedCipherSuites());

        Collections.sort(tlsVersions);
        Collections.sort(cipherSuites);

        String raw = String.join("|",
                request.getDomain(),
                request.getServerSigningPublicKey(),
                request.getServerEncryptionPublicKey(),
                request.getPolicy(),
                String.valueOf(request.getExpiresAt()),
                tlsVersions.toString(),
                cipherSuites.toString());

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    public VaultRegistrationResponse getCurrentBinding() {
        return currentBinding;
    }

    public boolean isRegistered() {
        return currentBinding != null;
    }
}
