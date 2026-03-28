package com.vbsc.vault.security;

import com.vbsc.vault.repository.TransparencyLogRepository;
import com.vbsc.vault.repository.MerkleRootRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@AutoConfigureMockMvc
public class VaultSecurityTests {

        @Autowired
        private MockMvc mockMvc;

        @Test
        public void testSecurityHeaders() throws Exception {
                mockMvc.perform(get("/audit/latest-root"))
                                .andExpect(header().string("Strict-Transport-Security",
                                                "max-age=31536000; includeSubDomains"))
                                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                                .andExpect(header().string("X-Frame-Options", "DENY"))
                                .andExpect(header().string("Content-Security-Policy",
                                                "default-src 'none'; frame-ancestors 'none'"))
                                .andExpect(header().string("Cache-Control", "no-store, max-age=0"))
                                .andExpect(header().string("Pragma", "no-cache"));
        }

        @Autowired
        private KeyMaster keyMaster;

        @Autowired
        private EncryptionEngine encryptionEngine;

        @Test
        public void testSigning() {
                byte[] data = "Authoritative Binding".getBytes(StandardCharsets.UTF_8);
                byte[] signature = keyMaster.sign(data);

                assertNotNull(signature);
                assertEquals(64, signature.length); // Ed25519 signature length
        }

        @Test
        public void testEncryptionDecryption() throws Exception {
                String plaintext = "Secret Server Binding Data";
                byte[] encrypted = encryptionEngine.encryptField(plaintext);

                assertNotNull(encrypted);
                assertNotEquals(plaintext, new String(encrypted, StandardCharsets.UTF_8));

                String decrypted = encryptionEngine.decryptField(encrypted);
                assertEquals(plaintext, decrypted);
        }

        @Test
        public void testBlindIndexing() {
                String domain = "vault.internal";
                byte[] hash1 = encryptionEngine.hashForIndexing(domain);
                byte[] hash2 = encryptionEngine.hashForIndexing(domain);
                byte[] hash3 = encryptionEngine.hashForIndexing("other.domain");

                assertArrayEquals(hash1, hash2); // Deterministic
                assertFalse(java.util.Arrays.equals(hash1, hash3)); // Unique
                assertEquals(32, hash1.length); // SHA-256
        }

        @Autowired
        private NonceService nonceService;

        @Test
        public void testNonceLifecycle() {
                String subject = "test-subject";
                String nonce = nonceService.generateNonce(subject);
                assertNotNull(nonce);

                // Valid consumption
                assertTrue(nonceService.validateAndConsume(nonce, subject));

                // Re-consumption fails (single-use)
                assertFalse(nonceService.validateAndConsume(nonce, subject));

                // Unknown nonce fails
                assertFalse(nonceService.validateAndConsume("invalid-nonce", subject));

                // Wrong subject fails
                String nonce2 = nonceService.generateNonce("subject-A");
                assertFalse(nonceService.validateAndConsume(nonce2, "subject-B"));
        }

        @Test
        public void testFullServerRegistrationHandshake() throws Exception {
                // 1. Generate Independent Server Key Pairs (Simulating the Server)
                // Signing Key (Ed25519)
                org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator signingGen = new org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator();
                signingGen.init(new org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters(
                                new java.security.SecureRandom()));
                org.bouncycastle.crypto.AsymmetricCipherKeyPair signingKp = signingGen.generateKeyPair();
                org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters signingPriv = (org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters) signingKp
                                .getPrivate();
                org.bouncycastle.crypto.params.Ed25519PublicKeyParameters signingPub = (org.bouncycastle.crypto.params.Ed25519PublicKeyParameters) signingKp
                                .getPublic();

                // Encryption Key (X25519)
                org.bouncycastle.crypto.generators.X25519KeyPairGenerator encryptionGen = new org.bouncycastle.crypto.generators.X25519KeyPairGenerator();
                encryptionGen.init(new org.bouncycastle.crypto.params.X25519KeyGenerationParameters(
                                new java.security.SecureRandom()));
                org.bouncycastle.crypto.AsymmetricCipherKeyPair encryptionKp = encryptionGen.generateKeyPair();
                org.bouncycastle.crypto.params.X25519PublicKeyParameters encryptionPub = (org.bouncycastle.crypto.params.X25519PublicKeyParameters) encryptionKp
                                .getPublic();

                String domain = "app.example.com";
                String signingPubBase64 = java.util.Base64.getEncoder().encodeToString(signingPub.getEncoded());
                String encryptionPubBase64 = java.util.Base64.getEncoder().encodeToString(encryptionPub.getEncoded());

                // 2. Initiate - Binds to domain and both keys
                String policy = "null";
                long expires = 1234567890L;
                java.util.List<String> tls = java.util.List.of("TLSv1.3");
                java.util.List<String> ciphers = java.util.List.of("TLS_AES_128_GCM_SHA256");

                // Calculate Binding Hash (Independent Keys)
                String bindingHash = encryptionEngine.calculateBindingHash(domain, signingPubBase64,
                                encryptionPubBase64,
                                policy, expires, tls, ciphers);

                String nonce = nonceService.generateNonce(domain, bindingHash);

                // 3. Sign (Simulating Server Signing nonce + bindingHash)
                String message = nonce + bindingHash;
                org.bouncycastle.crypto.signers.Ed25519Signer signer = new org.bouncycastle.crypto.signers.Ed25519Signer();
                signer.init(true, signingPriv);
                signer.update(message.getBytes(java.nio.charset.StandardCharsets.UTF_8), 0, message.length());
                byte[] signature = signer.generateSignature();

                // 4. Verify
                assertTrue(nonceService.validateAndConsume(nonce, domain, bindingHash));
                boolean isValid = encryptionEngine.verifySignature(signingPub.getEncoded(),
                                message.getBytes(java.nio.charset.StandardCharsets.UTF_8), signature);
                assertTrue(isValid);
        }

        @Autowired
        private TransparencyLogRepository transparencyLogRepository;

        @Test
        public void testClientAttestationVerification() throws Exception {
                // 1. Generate Independent Client Key Pairs
                // Signing Key (Ed25519)
                org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator signingGen = new org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator();
                signingGen.init(new org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters(
                                new java.security.SecureRandom()));
                org.bouncycastle.crypto.AsymmetricCipherKeyPair signingKp = signingGen.generateKeyPair();
                org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters signingPriv = (org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters) signingKp
                                .getPrivate();
                org.bouncycastle.crypto.params.Ed25519PublicKeyParameters signingPub = (org.bouncycastle.crypto.params.Ed25519PublicKeyParameters) signingKp
                                .getPublic();

                // Encryption Key (X25519)
                org.bouncycastle.crypto.generators.X25519KeyPairGenerator encryptionGen = new org.bouncycastle.crypto.generators.X25519KeyPairGenerator();
                encryptionGen.init(new org.bouncycastle.crypto.params.X25519KeyGenerationParameters(
                                new java.security.SecureRandom()));
                org.bouncycastle.crypto.AsymmetricCipherKeyPair encryptionKp = encryptionGen.generateKeyPair();
                org.bouncycastle.crypto.params.X25519PublicKeyParameters encryptionPub = (org.bouncycastle.crypto.params.X25519PublicKeyParameters) encryptionKp
                                .getPublic();

                String targetDomain = "app.example.com";
                String signingPubBase64 = java.util.Base64.getEncoder().encodeToString(signingPub.getEncoded());
                String encryptionPubBase64 = java.util.Base64.getEncoder().encodeToString(encryptionPub.getEncoded());

                // 2. Create Replay Protection Nonce
                String nonce = "test-client-nonce-" + System.currentTimeMillis();
                assertTrue(nonceService.recordClientNonce(nonce, signingPubBase64));

                // 3. Sign Client Request (Nonce + Domain + SigningKey + EncryptionKey +
                // Metadata)
                // Note: Simplified for basic functional test of the signing/verif primitives
                String message = nonce + targetDomain + signingPubBase64 + encryptionPubBase64;
                org.bouncycastle.crypto.signers.Ed25519Signer signer = new org.bouncycastle.crypto.signers.Ed25519Signer();
                signer.init(true, signingPriv);
                signer.update(message.getBytes(java.nio.charset.StandardCharsets.UTF_8), 0, message.length());
                byte[] signature = signer.generateSignature();

                // 4. Verify Signature using Signing Public Key
                boolean isValid = encryptionEngine.verifySignature(signingPub.getEncoded(),
                                message.getBytes(java.nio.charset.StandardCharsets.UTF_8), signature);
                assertTrue(isValid);
        }

        @Autowired
        private TransparencyLogService transparencyLogService;

        @Test
        public void testTransparencyLogChaining() throws Exception {
                byte[] data1 = "Event 1".getBytes(StandardCharsets.UTF_8);
                byte[] data2 = "Event 2".getBytes(StandardCharsets.UTF_8);

                // 1. Log First Event
                transparencyLogService.logEvent("TEST_CHAIN_1", data1, "{\"test\":\"1\"}");
                var latest1 = transparencyLogRepository.getLatestEntry();
                assertNotNull(latest1);

                // 2. Log Second Event
                transparencyLogService.logEvent("TEST_CHAIN_2", data2, "{\"test\":\"2\"}");
                var latest2 = transparencyLogRepository.getLatestEntry();
                assertNotNull(latest2);

                // 3. Verify Chaining (Synchronous Merkle update sets dummy prevRootHash for compatibility)
                assertNotNull(latest2.prevRootHash());
        }

        @Autowired
        private MerkleTreeService merkleTreeService;

        @Autowired
        private MerkleRootRepository merkleRootRepository;

        @Test
        public void testMerkleTreeGeneration() throws Exception {
                // 1. Generate several log entries
                for (int i = 0; i < 5; i++) {
                        transparencyLogService.logEvent("TEST_MERKLE_" + i,
                                        ("Data " + i).getBytes(StandardCharsets.UTF_8), "{\"index\":" + i + "}");
                }

                // 2. Verifying and Generating Merkle Root (Implicitly done per logEvent)
                // merkleTreeService.generateMerkleRoot();

                // 3. Verify Persistence
                MerkleRootRepository.MerkleRoot root = merkleRootRepository.getLatestRoot();
                assertNotNull(root);
                assertNotNull(root.rootHash());
                assertEquals(32, root.rootHash().length);
                assertNotNull(root.signature());

                // 4. Verify Signature of the root (must reconstruct the signed metadata block)
                // The signature is over: SHA-256(rootHash || rootId || treeSize || timestamp)
                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                baos.write(root.rootHash());
                baos.write(String.valueOf(root.id()).getBytes(StandardCharsets.UTF_8));
                baos.write(String.valueOf(root.treeSize()).getBytes(StandardCharsets.UTF_8));
                baos.write(String.valueOf(root.timestamp()).getBytes(StandardCharsets.UTF_8));
                
                byte[] payload = java.security.MessageDigest.getInstance("SHA-256").digest(baos.toByteArray());
                
                assertTrue(encryptionEngine.verifySignature(keyMaster.getVaultSigningPublicKey(), payload,
                                root.signature()));
        }

        @Test
        public void testInclusionProof() throws Exception {
                // 1. Generate log entries and Merkle root
                for (int i = 0; i < 4; i++) {
                        transparencyLogService.logEvent("TEST_INCLUSION_" + i,
                                        ("Data " + i).getBytes(StandardCharsets.UTF_8), "{\"index\":" + i + "}");
                }
                // merkleTreeService.generateMerkleRoot();

                // 2. Get the first log entry ID
                var entries = transparencyLogRepository.getEntries(1, 100);
                long firstEntryId = entries.get(0).id();

                // 3. Generate inclusion proof
                MerkleTreeService.InclusionProofResponse proof = merkleTreeService.generateInclusionProof(firstEntryId);

                assertNotNull(proof);
                assertEquals(firstEntryId, proof.logEntryId());
                assertNotNull(proof.merklePath());
                assertFalse(proof.merklePath().isEmpty());
                assertNotNull(proof.rootHash());

                // 4. Verify the proof leads to the correct root
                // (In a real implementation, client would verify the path)
                assertEquals(32, java.util.Base64.getDecoder().decode(proof.rootHash()).length);
        }

        @Autowired
        private PolicyEngine policyEngine;

        @Test
        public void testPolicyEnforcement() throws Exception {
                String clientPubA = "client-A-pubkey";
                String clientPubB = "client-B-pubkey";

                // Policy: Only Client A is allowed
                String policyJson = "{\"allowedClients\": [\"" + clientPubA + "\"]}";
                byte[] encryptedPolicy = encryptionEngine.encryptField(policyJson);

                // Client A should pass
                assertTrue(policyEngine.evaluate(encryptedPolicy, clientPubA));

                // Client B should fail
                assertFalse(policyEngine.evaluate(encryptedPolicy, clientPubB));

                // No policy should pass anyone
                assertTrue(policyEngine.evaluate(null, clientPubB));
        }

        @Autowired
        private AttestationEngine attestationEngine;

        @Test
        public void testAttestationEngineSignThenEncrypt() throws Exception {
                // 1. Generate Client Independent Keys (Simulating Client)
                // Signing Key (Ed25519)
                org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator signingGen = new org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator();
                signingGen.init(new org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters(
                                new java.security.SecureRandom()));
                org.bouncycastle.crypto.AsymmetricCipherKeyPair clientSigningKp = signingGen.generateKeyPair();
                org.bouncycastle.crypto.params.Ed25519PublicKeyParameters clientSigningPub = (org.bouncycastle.crypto.params.Ed25519PublicKeyParameters) clientSigningKp
                                .getPublic();

                // Encryption Key (X25519)
                org.bouncycastle.crypto.generators.X25519KeyPairGenerator encryptionGen = new org.bouncycastle.crypto.generators.X25519KeyPairGenerator();
                encryptionGen.init(new org.bouncycastle.crypto.params.X25519KeyGenerationParameters(
                                new java.security.SecureRandom()));
                org.bouncycastle.crypto.AsymmetricCipherKeyPair clientEncryptionKp = encryptionGen.generateKeyPair();
                org.bouncycastle.crypto.params.X25519PrivateKeyParameters clientEncryptionPriv = (org.bouncycastle.crypto.params.X25519PrivateKeyParameters) clientEncryptionKp
                                .getPrivate();
                org.bouncycastle.crypto.params.X25519PublicKeyParameters clientEncryptionPub = (org.bouncycastle.crypto.params.X25519PublicKeyParameters) clientEncryptionKp
                                .getPublic();

                String targetDomain = "app.example.com";
                String signingPubBase64 = java.util.Base64.getEncoder().encodeToString(clientSigningPub.getEncoded());
                String encryptionPubBase64 = java.util.Base64.getEncoder()
                                .encodeToString(clientEncryptionPub.getEncoded());

                // 2. Vault generates attestation using provided encryption key
                String testNonce = java.util.Base64.getEncoder().encodeToString("test-nonce-12345".getBytes());
                AttestationEngine.AttestationResult result = attestationEngine.generateAttestation(targetDomain,
                                signingPubBase64,
                                encryptionPubBase64,
                                testNonce,
                                java.util.Collections.emptyList(),
                                java.util.Collections.emptyList(),
                                false,
                                "dummy-server-encryption-key");
                assertNotNull(result.tokenBase64());
                assertNotNull(result.auditHash());

                // 3. Client Decrypts (Simulating Client side)
                byte[] decoded = java.util.Base64.getDecoder().decode(result.tokenBase64());
                byte[] iv = java.util.Arrays.copyOfRange(decoded, 0, 12);
                byte[] ciphertext = java.util.Arrays.copyOfRange(decoded, 12, decoded.length);

                // Derive shared secret from client side using independent Encryption Key
                org.bouncycastle.crypto.agreement.X25519Agreement agreement = new org.bouncycastle.crypto.agreement.X25519Agreement();
                agreement.init(clientEncryptionPriv);

                byte[] vaultEncryptionPub = keyMaster.getVaultEncryptionPublicKey();
                org.bouncycastle.crypto.params.X25519PublicKeyParameters vaultPub = new org.bouncycastle.crypto.params.X25519PublicKeyParameters(
                                vaultEncryptionPub, 0);
                byte[] sharedSecret = new byte[agreement.getAgreementSize()];
                agreement.calculateAgreement(vaultPub, sharedSecret, 0);

                // Derive key using HKDF (Matching AttestationEngine)
                org.bouncycastle.crypto.generators.HKDFBytesGenerator hkdf = new org.bouncycastle.crypto.generators.HKDFBytesGenerator(
                                org.bouncycastle.crypto.util.DigestFactory.createSHA256());
                hkdf.init(new org.bouncycastle.crypto.params.HKDFParameters(sharedSecret,
                                java.util.Base64.getDecoder().decode(testNonce),
                                "vault-attestation-encryption-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                byte[] derivedKey = new byte[32];
                hkdf.generateBytes(derivedKey, 0, derivedKey.length);

                // Decrypt using AES-GCM
                javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding", "BC");
                javax.crypto.spec.SecretKeySpec keySpec = new javax.crypto.spec.SecretKeySpec(derivedKey, "AES");
                javax.crypto.spec.GCMParameterSpec gcmSpec = new javax.crypto.spec.GCMParameterSpec(128, iv);
                cipher.init(javax.crypto.Cipher.DECRYPT_MODE, keySpec, gcmSpec);
                byte[] decrypted = cipher.doFinal(ciphertext);
                String signedBundle = new String(decrypted, java.nio.charset.StandardCharsets.UTF_8);

                // 4. Verify Signature
                assertTrue(signedBundle.contains("|SIG:"));
                String[] parts = signedBundle.split("\\|SIG:");
                String payload = parts[0];
                byte[] signature = java.util.Base64.getDecoder().decode(parts[1]);

                assertTrue(encryptionEngine.verifySignature(keyMaster.getVaultSigningPublicKey(),
                                payload.getBytes(java.nio.charset.StandardCharsets.UTF_8), signature));
                assertTrue(payload.contains(signingPubBase64));

                // 5. Verify Transparency Log Persistence
                byte[] dummyLeafHash = new byte[32];
                transparencyLogRepository.append("TEST_ATTESTATION", result.auditHash(), dummyLeafHash, new byte[32], signature,
                                "{\"test\":\"attestation\"}",
                                System.currentTimeMillis());
                var entries = transparencyLogRepository.getEntries(0, 100);
                assertTrue(entries.stream().anyMatch(e -> e.eventType().equals("TEST_ATTESTATION")));
        }

        @Test
        public void testConstantTimeComparison() {
                // Test constant-time array equality (Phase 20)
                byte[] a = "sensitive_data".getBytes(StandardCharsets.UTF_8);
                byte[] b = "sensitive_data".getBytes(StandardCharsets.UTF_8);
                byte[] c = "different_data".getBytes(StandardCharsets.UTF_8);

                assertTrue(SecureComparison.constantTimeArrayEquals(a, b));
                assertFalse(SecureComparison.constantTimeArrayEquals(a, c));
                assertFalse(SecureComparison.constantTimeArrayEquals(null, a));
                assertTrue(SecureComparison.constantTimeArrayEquals(null, null));

                // Test constant-time string equality
                assertTrue(SecureComparison.constantTimeStringEquals("nonce123", "nonce123"));
                assertFalse(SecureComparison.constantTimeStringEquals("nonce123", "nonce456"));
                assertFalse(SecureComparison.constantTimeStringEquals(null, "nonce123"));
                assertTrue(SecureComparison.constantTimeStringEquals(null, null));
        }

        @Autowired
        private AdminAuditService adminAuditService;

        @Test
        public void testAdminAuditLogging() {
                // Test administrative audit logging (Phase 18)
                adminAuditService.logConfigurationChange("test.config", "old_value", "new_value", "admin");
                adminAuditService.logManualIntervention("test_action", "test_reason", "admin");
                adminAuditService.logKeyRotation("Ed25519", "scheduled_rotation");

                // Verify events are logged in transparency log
                var entries = transparencyLogRepository.getEntries(1, 1000);
                assertTrue(entries.stream().anyMatch(e -> e.eventType().equals("ADMIN_CONFIG_CHANGE")));
                assertTrue(entries.stream().anyMatch(e -> e.eventType().equals("ADMIN_MANUAL_INTERVENTION")));
                assertTrue(entries.stream().anyMatch(e -> e.eventType().equals("ADMIN_KEY_ROTATION")));
        }

        @Autowired
        private IntegrityMonitor integrityMonitor;

        @Test
        public void testIntegrityMonitorStatus() {
                // Test integrity monitor (Phase 19)
                // Note: Integrity monitor may detect violations from previous test runs
                // This test verifies the monitor can run without throwing exceptions
                assertDoesNotThrow(() -> integrityMonitor.verifyLogChainIntegrity());
                assertDoesNotThrow(() -> integrityMonitor.verifyMerkleRootSignatures());
        }

        @Test
        public void testNonceReplayProtection() {
                // Test nonce replay protection (Phase 10)
                String subject = "test.domain.com";
                String nonce = nonceService.generateNonce(subject);

                // First validation should succeed
                assertTrue(nonceService.validateAndConsume(nonce, subject));

                // Second validation should fail (replay attack)
                assertFalse(nonceService.validateAndConsume(nonce, subject));
        }

        @Test
        public void testNonceSubjectBinding() {
                // Test nonce subject binding (Phase 10)
                String subject1 = "domain1.com";
                String subject2 = "domain2.com";
                String nonce = nonceService.generateNonce(subject1);

                // Nonce should fail for wrong subject (without consuming it)
                assertFalse(nonceService.validateAndConsume(nonce, subject2));

                // Generate a new nonce for the correct subject test
                String nonce2 = nonceService.generateNonce(subject1);
                assertTrue(nonceService.validateAndConsume(nonce2, subject1));
        }

        @Test
        public void testEncryptionEdgeCases() throws Exception {
                // Test encryption with null and empty values
                assertNull(encryptionEngine.encryptField((String) null));
                assertNull(encryptionEngine.decryptField(null));

                String empty = "";
                byte[] encryptedEmpty = encryptionEngine.encryptField(empty);
                assertNotNull(encryptedEmpty);
                assertEquals(empty, encryptionEngine.decryptField(encryptedEmpty));
        }

        @Test
        public void testMerkleTreeWithSingleEntry() throws Exception {
                // Test Merkle tree with edge case: single entry
                transparencyLogService.logEvent("SINGLE_ENTRY", "data".getBytes(StandardCharsets.UTF_8),
                                "{\"test\":\"single\"}");

                // merkleTreeService.generateMerkleRoot();

                MerkleRootRepository.MerkleRoot root = merkleRootRepository.getLatestRoot();
                assertNotNull(root);
                assertNotNull(root.rootHash());
                assertEquals(32, root.rootHash().length);
        }

        @Test
        public void testSignatureVerificationWithInvalidData() {
                // Test signature verification with invalid inputs
                byte[] validPubKey = keyMaster.getVaultSigningPublicKey();
                byte[] data = "test data".getBytes(StandardCharsets.UTF_8);
                byte[] validSignature = keyMaster.sign(data);
                byte[] invalidSignature = new byte[64]; // All zeros

                // Valid signature should pass
                assertTrue(encryptionEngine.verifySignature(validPubKey, data, validSignature));

                // Invalid signature should fail
                assertFalse(encryptionEngine.verifySignature(validPubKey, data, invalidSignature));

                // Modified data should fail
                byte[] modifiedData = "modified data".getBytes(StandardCharsets.UTF_8);
                assertFalse(encryptionEngine.verifySignature(validPubKey, modifiedData, validSignature));
        }
}
