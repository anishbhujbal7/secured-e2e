package com.vbsc.vault.controller;

import com.vbsc.vault.dto.ClientAttestation;
import com.vbsc.vault.security.AttestationEngine;
import com.vbsc.vault.security.EncryptionEngine;
import com.vbsc.vault.security.KeyMaster;
import com.vbsc.vault.security.NonceService;
import com.vbsc.vault.security.PolicyEngine;
import com.vbsc.vault.security.TransparencyLogService;
import com.vbsc.vault.repository.ServerBindingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Base64;
import java.nio.charset.StandardCharsets;

/**
 * ClientAttestationController: Handles client-side attestation requests.
 */
@lombok.extern.slf4j.Slf4j
@RestController
@RequestMapping("/client/attest")
@RequiredArgsConstructor
public class ClientAttestationController {

        private final NonceService nonceService;
        private final KeyMaster keyMaster;
        private final EncryptionEngine encryptionEngine;
        private final ServerBindingRepository serverBindingRepository;
        private final PolicyEngine policyEngine;
        private final AttestationEngine attestationEngine;
        private final TransparencyLogService transparencyLogService;
        private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

        /**
         * Phase 9: Verify Client Request (Client-Generated Nonce Flow)
         * Verifies client signature, freshness (nonce + timestamp), and policy.
         */
        @PostMapping("/verify")
        public ResponseEntity<?> verify(@RequestBody ClientAttestation.AttestationRequest request) {
            try {
                // 1. Validate Timestamp (Window Check: ±5 minutes)
                long now = System.currentTimeMillis();
                long window = java.time.Duration.ofMinutes(5).toMillis();
                if (Math.abs(now - request.getTimestamp()) > window) {
                        return ResponseEntity.status(403).body("Request timestamp outside validity window");
                }

                // 2. Validate Nonce (Replay Protection)
                // Bind nonce to client signing public key
                if (!nonceService.recordClientNonce(request.getClientNonce(), request.getClientSigningPublicKey())) {
                        return ResponseEntity.status(403).body("Nonce reuse detected (Replay Attack)");
                }

                // 3. Prepare Message for Signature Verification
                // Structure: clientNonce + targetDomain + clientSigningPublicKey +
                // clientEncryptionPublicKey + timestamp + tlsVersions + cipherSuites +
                // dnsPreference
                String tlsStr = (request.getTlsVersions() == null || request.getTlsVersions().isEmpty())
                                ? "[]"
                                : request.getTlsVersions().toString();

                String cipherStr = (request.getCipherSuites() == null || request.getCipherSuites().isEmpty())
                                ? "[]"
                                : request.getCipherSuites().toString();

                String dnsStr = (request.getDnsPreference() != null && request.getDnsPreference())
                                ? "true"
                                : "false";

                String message = request.getClientNonce()
                                + request.getTargetDomain()
                                + request.getClientSigningPublicKey()
                                + request.getClientEncryptionPublicKey()
                                + request.getTimestamp()
                                + tlsStr
                                + cipherStr
                                + dnsStr;

                byte[] signingPublicKeyBytes = Base64.getDecoder().decode(request.getClientSigningPublicKey());
                byte[] signatureBytes = Base64.getDecoder().decode(request.getSignature());

                // 4. Verify Client Signature using Signing Public Key (Ed25519)
                if (!encryptionEngine.verifySignature(signingPublicKeyBytes, message.getBytes(StandardCharsets.UTF_8),
                                signatureBytes)) {
                        return ResponseEntity.status(403).body("Invalid client signature");
                }

                // 5. Check if target server exists
                byte[] domainHash = encryptionEngine.hashForIndexing(request.getTargetDomain());
                var bindingOpt = serverBindingRepository.findByDomainHash(domainHash);
                if (bindingOpt.isEmpty()) {
                        return ResponseEntity.status(404).body("Target server domain not registered in Vault");
                }

                // 6. Evaluate Capabilities & Extract Server Key
                String bindingJson = encryptionEngine.decryptField(bindingOpt.get().bindingDataEnc());
                com.fasterxml.jackson.databind.JsonNode bindingNode = objectMapper.readTree(bindingJson);
                String serverEncryptionKey = bindingNode.path("encryptionPublicKey").asText();

                var negotiation = policyEngine.evaluateCapabilities(
                                bindingOpt.get().bindingDataEnc(),
                                request.getTlsVersions(),
                                request.getCipherSuites());

                // Strict Policy: If negotiation fails (empty intersection), reject.
                if ((request.getTlsVersions() != null && !request.getTlsVersions().isEmpty()
                                && negotiation.tlsVersions().isEmpty()) ||
                                (request.getCipherSuites() != null && !request.getCipherSuites().isEmpty()
                                                && negotiation.cipherSuites().isEmpty())) {
                        return ResponseEntity.status(403)
                                        .body("Policy violation: No matching capabilities (TLS/Cipher)");
                }

                // 7. Generate Attestation
                // Use provided encryption key for response encryption
                AttestationEngine.AttestationResult result = attestationEngine.generateAttestation(
                                request.getTargetDomain(),
                                request.getClientSigningPublicKey(),
                                request.getClientEncryptionPublicKey(),
                                request.getClientNonce(),
                                negotiation.tlsVersions(),
                                negotiation.cipherSuites(),
                                request.getDnsPreference() != null && request.getDnsPreference(),
                                serverEncryptionKey);

                // 8. Record in Transparency Log
                byte[] attestationBytes = result.tokenBase64().getBytes(StandardCharsets.UTF_8);
                byte[] attestationHash = java.security.MessageDigest.getInstance("SHA-256").digest(attestationBytes);
                
                byte[] clientPubKeyHash = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(Base64.getDecoder().decode(request.getClientSigningPublicKey()));
                
                byte[] targetDomainHash = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(request.getTargetDomain().getBytes(StandardCharsets.UTF_8));

                String tlsJson = negotiation.tlsVersions().stream().map(s -> "\"" + s + "\"")
                                .reduce((a, b) -> a + "," + b).orElse("");
                String cipherJson = negotiation.cipherSuites().stream().map(s -> "\"" + s + "\"")
                                .reduce((a, b) -> a + "," + b).orElse("");

                String metadata = String.format(
                                "{\"domain\":\"%s\",\"client_signing_key\":\"%s\",\"client_encryption_key\":\"%s\",\"nonce\":\"%s\",\"tls\":[%s],\"ciphers\":[%s],\"attestation_hash\":\"%s\",\"status\":\"SUCCESS\"}",
                                request.getTargetDomain(),
                                request.getClientSigningPublicKey(),
                                request.getClientEncryptionPublicKey(),
                                request.getClientNonce(),
                                tlsJson,
                                cipherJson,
                                Base64.getEncoder().encodeToString(attestationHash));

                transparencyLogService.logAttestation(attestationHash, clientPubKeyHash, targetDomainHash, metadata);

                ClientAttestation.AttestationResponse response = new ClientAttestation.AttestationResponse();
                response.setAttestation(result.tokenBase64());
                response.setVaultIdentity(Base64.getEncoder().encodeToString(keyMaster.getVaultSigningPublicKey()));

                return ResponseEntity.ok(response);
            } catch (Exception e) {
                log.error("ERROR in /client/attest/verify for domain {}: {}", request.getTargetDomain(), e.getMessage(), e);
                return ResponseEntity.status(500).body("Internal Server Error: " + e.getMessage());
            }
        }
}
