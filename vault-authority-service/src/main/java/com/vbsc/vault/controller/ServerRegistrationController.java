package com.vbsc.vault.controller;

import com.vbsc.vault.dto.ServerRegistration;
import com.vbsc.vault.security.KeyMaster;
import com.vbsc.vault.security.NonceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vbsc.vault.security.EncryptionEngine;
import com.vbsc.vault.repository.ServerBindingRepository;
import com.vbsc.vault.security.TransparencyLogService;
import com.vbsc.vault.security.AdminAuditService;
import com.vbsc.vault.repository.BlacklistRepository;
import com.vbsc.vault.security.SecurityLogger;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Base64;
import java.nio.charset.StandardCharsets;

/**
 * ServerRegistrationController: Handles the mandatory challenge-response
 * process for server registration.
 */
@RestController
@RequestMapping("/server/register")
@RequiredArgsConstructor
public class ServerRegistrationController {

        private final NonceService nonceService;
        private final KeyMaster keyMaster;
        private final EncryptionEngine encryptionEngine;
        private final ServerBindingRepository serverBindingRepository;
        private final TransparencyLogService transparencyLogService;
        private final AdminAuditService adminAuditService;
        private final BlacklistRepository blacklistRepository;
        private final SecurityLogger securityLogger;

        /**
         * Phase 6: Initiate Registration
         * Generates a challenge nonce bound to the specific binding state.
         */
        @PostMapping("/initiate")
        public ResponseEntity<ServerRegistration.InitiateResponse> initiate(
                        @RequestBody ServerRegistration.InitiateRequest request,
                        HttpServletRequest servletRequest) {

                String ip = servletRequest.getRemoteAddr();
                try {
                        // 1. Security Checks
                        if (blacklistRepository.isIpBlocked(ip)) {
                                throw new SecurityException("IP is blocked");
                        }
                        byte[] domainHash = encryptionEngine.hashForIndexing(request.getDomain());
                        if (blacklistRepository.isServerBlocked(domainHash)) {
                                throw new SecurityException("Server domain is blocked");
                        }

                        // Calculate binding hash based on request params (Independent Keys)
                        String bindingHash = encryptionEngine.calculateBindingHash(
                                        request.getDomain(),
                                        request.getServerSigningPublicKey(),
                                        request.getServerEncryptionPublicKey(),
                                        request.getPolicy(),
                                        request.getExpiresAt(),
                                        request.getSupportedTlsVersions(),
                                        request.getSupportedCipherSuites());

                        // Generate nonce bound to (Domain + BindingHash)
                        String nonce = nonceService.generateNonce(request.getDomain(), bindingHash);

                        ServerRegistration.InitiateResponse response = new ServerRegistration.InitiateResponse();
                        response.setNonce(nonce);
                        response.setVaultIdentity(
                                        Base64.getEncoder().encodeToString(keyMaster.getVaultSigningPublicKey()));

                        return ResponseEntity.ok(response);
                } catch (Exception e) {
                        securityLogger.log(ip, "INITIATE_FAIL", "WARNING",
                                        "Domain: " + request.getDomain() + " - " + e.getMessage());
                        throw new RuntimeException("Registration Initiation Failed", e);
                }
        }

        /**
         * Phase 7 & 8: Complete Registration
         * Verifies the signature (over nonce+bindingHash) and persists the binding.
         */
        @PostMapping("/complete")
        public ResponseEntity<String> complete(@RequestBody ServerRegistration.CompleteRequest request,
                        HttpServletRequest servletRequest)
                        throws Exception {
                String ip = servletRequest.getRemoteAddr();
                try {
                        // Security Checks
                        if (blacklistRepository.isIpBlocked(ip))
                                throw new SecurityException("IP Blocked");

                        // 1. Re-calculate binding hash to verify it matches the initiated state
                        String bindingHash = encryptionEngine.calculateBindingHash(
                                        request.getDomain(),
                                        request.getServerSigningPublicKey(),
                                        request.getServerEncryptionPublicKey(),
                                        request.getPolicy(),
                                        request.getExpiresAt(),
                                        request.getSupportedTlsVersions(),
                                        request.getSupportedCipherSuites());

                        // 2. Validate Nonce (Matches Domain AND BindingHash)
                        if (!nonceService.validateAndConsume(request.getNonce(), request.getDomain(), bindingHash)) {
                                throw new SecurityException("Invalid nonce or binding mismatch");
                        }

                        // 3. Prepare Message for Verification
                        // Protocol: Sign(nonce + bindingHash)
                        String message = request.getNonce() + bindingHash;
                        byte[] signingPublicKeyBytes = Base64.getDecoder().decode(request.getServerSigningPublicKey());
                        byte[] signatureBytes = Base64.getDecoder().decode(request.getSignature());

                        // 4. Verify Signature using Signing Public Key (Ed25519)
                        if (!encryptionEngine.verifySignature(signingPublicKeyBytes,
                                        message.getBytes(StandardCharsets.UTF_8),
                                        signatureBytes)) {
                                throw new SecurityException("Invalid cryptographic signature");
                        }

                        // 5. Persistence (Phase 8 & 11)
                        byte[] domainHash = encryptionEngine.hashForIndexing(request.getDomain());
                        if (blacklistRepository.isServerBlocked(domainHash))
                                throw new SecurityException("Server Blocked");

                        // Encrypt binding data
                        // Construct JSON manually
                        String tlsJson = request.getSupportedTlsVersions() != null
                                        ? request.getSupportedTlsVersions().stream().map(s -> "\"" + s + "\"")
                                                        .reduce((a, b) -> a + "," + b)
                                                        .orElse("")
                                        : "";
                        String ciphersJson = request.getSupportedCipherSuites() != null
                                        ? request.getSupportedCipherSuites().stream().map(s -> "\"" + s + "\"")
                                                        .reduce((a, b) -> a + "," + b)
                                                        .orElse("")
                                        : "";

                        String bindingDataJson = String.format(
                                        "{\"domain\":\"%s\",\"tlsVersions\":[%s],\"cipherSuites\":[%s],\"encryptionPublicKey\":\"%s\"}",
                                        request.getDomain(),
                                        tlsJson,
                                        ciphersJson,
                                        request.getServerEncryptionPublicKey());

                        byte[] bindingDataEnc = encryptionEngine.encryptField(bindingDataJson);
                        byte[] serverSigningPublicKeyEnc = encryptionEngine.encryptField(signingPublicKeyBytes);
                        byte[] policyEnc = request.getPolicy() != null
                                        ? encryptionEngine.encryptField(request.getPolicy())
                                        : null;

                        serverBindingRepository.save(
                                        domainHash,
                                        bindingDataEnc,
                                        serverSigningPublicKeyEnc,
                                        policyEnc,
                                        System.currentTimeMillis(),
                                        request.getExpiresAt());

                        // 6. Transparency Log (Phase 14: Chained)
                        String metadata = String.format(
                                        "{\"domain\":\"%s\",\"ip\":\"%s\",\"status\":\"SUCCESS\",\"details\":\"Server registered successfully\"}",
                                        request.getDomain(), ip);
                        transparencyLogService.logEvent("SERVER_REGISTERED", domainHash, metadata);

                        // 7. Administrative Audit (Phase 18: Comprehensive)
                        adminAuditService.logServerBindingChange(request.getDomain(), "REGISTERED",
                                        "New server registration");

                        return ResponseEntity.ok("Server registered successfully");
                } catch (Exception e) {
                        securityLogger.log(ip, "COMPLETE_FAIL", "WARNING",
                                        "Domain: " + request.getDomain() + " - " + e.getMessage());
                        throw e;
                }
        }
}
