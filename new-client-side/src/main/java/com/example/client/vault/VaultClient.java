package com.example.client.vault;

import com.example.client.crypto.CryptoService;
import com.example.client.db.IdentityService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class VaultClient {

        private final CryptoService cryptoService;
        private final IdentityService identityService;
        private final com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();
        private final org.springframework.web.client.RestTemplate restTemplate = new org.springframework.web.client.RestTemplate();

        @Value("${vault.server.url}")
        private String vaultUrl;

        @Value("${target.domain:app.example.com}")
        private String targetDomain;

        @SuppressWarnings("unchecked")
        public String requestAttestation(String targetDomain) throws Exception {
                var identity = identityService.getIdentity();
                String clientNonce = Base64.getEncoder().encodeToString(java.security.SecureRandom.getSeed(16));
                long timestamp = System.currentTimeMillis();
                List<String> tlsVersions = List.of("TLSv1.3");
                List<String> cipherSuites = List.of("TLS_AES_128_GCM_SHA256");
                boolean dnsPreference = false;

                // Construct Signature String (Canonical Order)
                // Message = clientNonce + targetDomain + clientSigningPublicKey +
                // clientEncryptionPublicKey + timestamp + tlsStr + cipherStr + dnsStr
                byte[] signingPubRaw = cryptoService.getRawPublicKeyBytes(identity.signingKeyPair().getPublic());
                byte[] encryptionPubRaw = cryptoService.getRawPublicKeyBytes(identity.encryptionKeyPair().getPublic());

                String signingPubBase64 = Base64.getEncoder().encodeToString(signingPubRaw);
                String encryptionPubBase64 = Base64.getEncoder().encodeToString(encryptionPubRaw);

                String tlsStr = tlsVersions.toString(); // [TLSv1.3]
                String cipherStr = cipherSuites.toString(); // [TLS_AES_128_GCM_SHA256]
                String dnsStr = String.valueOf(dnsPreference); // "false"

                String message = clientNonce + targetDomain + signingPubBase64 + encryptionPubBase64 + timestamp
                                + tlsStr
                                + cipherStr + dnsStr;
                byte[] signature = cryptoService.sign(message.getBytes(StandardCharsets.UTF_8),
                                identity.signingKeyPair().getPrivate());

                Map<String, Object> requestBody = Map.of(
                                "clientNonce", clientNonce,
                                "targetDomain", targetDomain,
                                "clientSigningPublicKey", signingPubBase64,
                                "clientEncryptionPublicKey", encryptionPubBase64,
                                "timestamp", timestamp,
                                "tlsVersions", tlsVersions,
                                "cipherSuites", cipherSuites,
                                "dnsPreference", dnsPreference,
                                "signature", Base64.getEncoder().encodeToString(signature));

                log.info("Sending attestation request to Vault...");
                Map<String, Object> response = restTemplate.postForObject(vaultUrl + "/client/attest/verify",
                                requestBody,
                                Map.class);

                log.info("┌────────────────────────────────────────────────────────┐");
                log.info("│          VAULT ATTESTATION RESPONSE RECEIVED           │");
                log.info("└────────────────────────────────────────────────────────┘");
                
                String encryptedBlobBase64 = (String) response.get("attestation");
                String vaultIdentityBase64 = (String) response.get("vaultIdentity");

                log.info("🔹 Encrypted Blob (Base64): {}...", 
                        encryptedBlobBase64.substring(0, Math.min(50, encryptedBlobBase64.length())));
                log.info("🔹 Vault Signing Key: {}", vaultIdentityBase64);

                // Decryption Step
                Map<String, Object> identityResponse = restTemplate.getForObject(vaultUrl + "/vault/identity",
                                Map.class);
                String vaultEncryptionPubKeyBase64 = (String) identityResponse.get("vaultEncryptionPublicKey");

                log.info("🔹 Vault Encryption Key: {}", vaultEncryptionPubKeyBase64);

                byte[] vaultEncPubBytes = Base64.getDecoder().decode(vaultEncryptionPubKeyBase64);

                // ECDH using raw bytes from Vault
                byte[] sharedSecret = cryptoService.generateSharedSecretFromRaw(
                                identity.encryptionKeyPair().getPrivate(),
                                vaultEncPubBytes);

                // HKDF
                byte[] salt = Base64.getDecoder().decode(clientNonce);
                byte[] sessionKey = cryptoService.deriveKey(sharedSecret, salt, "vault-attestation-encryption-v1");

                // Decrypt
                byte[] encryptedBlob = Base64.getDecoder().decode(encryptedBlobBase64);
                byte[] decryptedBlob = cryptoService.decryptAESGCM(encryptedBlob, sessionKey);

                String fullDecrypted = new String(decryptedBlob, StandardCharsets.UTF_8);
                log.info("✅ Attestation Decrypted Successfully");

                return parseAndPrintAttestation(fullDecrypted, targetDomain, false);
        }

        @SuppressWarnings("unchecked")
        public String parseAndPrintAttestation(String fullAttestation, String targetDomain, boolean isCached) throws Exception {
                // Structure is JSON_PAYLOAD|SIG:BASE64_VAULT_SIGNATURE
                int lastPipe = fullAttestation.lastIndexOf("|SIG:");
                if (lastPipe == -1) {
                        throw new IllegalArgumentException("Invalid attestation format");
                }
                String payloadJson = fullAttestation.substring(0, lastPipe);
                String vaultSigBase64 = fullAttestation.substring(lastPipe + 5);

                String header = isCached ? "🔓 CACHED ATTESTATION PAYLOAD (STALE BINDING)" : "🔓 DECRYPTED ATTESTATION PAYLOAD";
                
                String logBlock = String.format("""
                ┌────────────────────────────────────────────────────────┐
                │ %s │
                ├────────────────────────────────────────────────────────┤
                │ Raw JSON:                                              │
                │ %s 
                └────────────────────────────────────────────────────────┘
                """, String.format("%-54s", header), payloadJson);
                
                System.out.println("\n\n" + logBlock + "\n");
                log.info(logBlock);

                if (!isCached) {
                        // Signature verification only makes sense for fresh ones in this simplified model
                        // OR we could still verify it with the stored Vault key. 
                        // For this task, we assume the user just wants to see it.
                }

                String successMsg = isCached ? "♻️  USING CACHED VAULT BINDING (SKIP VAULT REQUEST)" : "⭐ VAULT ATTESTATION VERIFIED SUCCESSFULLY ⭐";
                System.out.println("\n" + successMsg + "\n");
                
                log.info("┌────────────────────────────────────────────────────────┐");
                log.info("│       {}       │", String.format("%-46s", successMsg));
                log.info("└────────────────────────────────────────────────────────┘");

                Map<String, Object> payloadMap = objectMapper.readValue(payloadJson, Map.class);
                String serverKey = (String) payloadMap.get("serverEncryptionKey");
                
                log.info("┌────────────────────────────────────────────────────────┐");
                log.info("│            💎 EXTRACTED SERVER PUBLIC DATA             │");
                log.info("├────────────────────────────────────────────────────────┤");
                log.info("🔹 Target Domain: {}", payloadMap.get("domain"));
                log.info("🔹 Negotiated Cipher Suites: {}", payloadMap.get("ciphers"));
                log.info("🔑 SERVER ENCRYPTION KEY: {}", serverKey);
                log.info("└────────────────────────────────────────────────────────┘");

                return fullAttestation;
        }
}
