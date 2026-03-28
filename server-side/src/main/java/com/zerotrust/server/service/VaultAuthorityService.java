package com.zerotrust.server.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class VaultAuthorityService {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.vault.url}")
    private String vaultUrl;

    @Value("${app.server.domain}")
    private String serverDomain;

    private String cachedVaultPubKey;
    private long lastCacheUpdate = 0;
    private static final long CACHE_TTL = 3600000; // 1 hour

    /**
     * Verifies a Vault-signed attestation.
     * Format: JSON_PAYLOAD|SIG:BASE64_SIGNATURE
     */
    public boolean verifyAttestation(String attestationBundle, String expectedClientId) {
        try {
            int lastPipe = attestationBundle.lastIndexOf("|SIG:");
            if (lastPipe == -1) return false;

            String payloadJson = attestationBundle.substring(0, lastPipe);
            String signatureBase64 = attestationBundle.substring(lastPipe + 5);
            byte[] signature = Base64.getDecoder().decode(signatureBase64);

            // 1. Parse payload to verify domain, timestamp, and identity
            Map<String, Object> payload = objectMapper.readValue(payloadJson, Map.class);
            String domain = (String) payload.get("domain");
            Long timestamp = (Long) payload.get("timestamp");
            String clientSigningKeyBase64 = (String) payload.get("clientSigningPublicKey");

            // Simple Identity Check: In this simplified flow, we trust the Vault's attestation
            // but we ensure it was issued for the correct domain and is fresh.
            if (!serverDomain.equals(domain)) {
                log.error("Attestation domain mismatch. Expected: {}, Got: {}", serverDomain, domain);
                return false;
            }

            if (Math.abs(System.currentTimeMillis() - timestamp) > 300000) { // 5 min window
                log.error("Attestation expired or timestamp out of sync");
                return false;
            }

            // 2. Fetch/Cache Vault Identity (Public Key)
            String vaultPubKeyBase64 = getOrFetchVaultPublicKey();
            byte[] vaultPubKeyBytes = Base64.getDecoder().decode(vaultPubKeyBase64);

            // 3. Verify Signature
            Ed25519PublicKeyParameters publicKeyParams = new Ed25519PublicKeyParameters(vaultPubKeyBytes, 0);
            Ed25519Signer verifier = new Ed25519Signer();
            verifier.init(false, publicKeyParams);
            byte[] messageBytes = payloadJson.getBytes(StandardCharsets.UTF_8);
            verifier.update(messageBytes, 0, messageBytes.length);

            boolean valid = verifier.verifySignature(signature);
            log.info("Attestation verification for {} result: {}", expectedClientId, valid);
            return valid;

        } catch (Exception e) {
            log.error("Error verifying attestation for {}: {}", expectedClientId, e.getMessage());
            return false;
        }
    }

    private synchronized String getOrFetchVaultPublicKey() {
        if (cachedVaultPubKey != null && (System.currentTimeMillis() - lastCacheUpdate < CACHE_TTL)) {
            return cachedVaultPubKey;
        }
        cachedVaultPubKey = fetchVaultPublicKey();
        lastCacheUpdate = System.currentTimeMillis();
        return cachedVaultPubKey;
    }

    private String fetchVaultPublicKey() {
        try {
            Map<String, Object> response = restTemplate.getForObject(vaultUrl + "/vault/identity", Map.class);
            return (String) response.get("vaultSigningPublicKey"); // Corresponds to KeyMaster.getVaultSigningPublicKey
        } catch (Exception e) {
            log.error("Failed to fetch Vault public key: {}", e.getMessage());
            throw new RuntimeException("Vault identity unavailable");
        }
    }

    public String extractClientPublicKey(String attestationBundle) {
        try {
            int lastPipe = attestationBundle.lastIndexOf("|SIG:");
            if (lastPipe == -1) return null;
            String payloadJson = attestationBundle.substring(0, lastPipe);
            Map<String, Object> payload = objectMapper.readValue(payloadJson, Map.class);
            return (String) payload.get("client");
        } catch (Exception e) {
            log.error("Error extracting public key: {}", e.getMessage());
            return null;
        }
    }
}
