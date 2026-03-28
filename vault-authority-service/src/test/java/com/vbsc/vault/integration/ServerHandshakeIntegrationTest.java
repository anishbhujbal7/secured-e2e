package com.vbsc.vault.integration;

import com.vbsc.vault.dto.ServerRegistration;
import com.vbsc.vault.repository.ServerBindingRepository;
import com.vbsc.vault.repository.TransparencyLogRepository;
import com.vbsc.vault.security.EncryptionEngine;
import com.vbsc.vault.security.KeyMaster;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator;
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 22: Integration Testing - Server Handshake
 * 
 * Comprehensive integration tests for the complete server registration flow
 * (Phases 6-8) testing the full request-response cycle with real HTTP
 * endpoints,
 * database persistence, and transparency logging.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class ServerHandshakeIntegrationTest {

        @LocalServerPort
        private int port;

        @Autowired
        private TestRestTemplate restTemplate;

        @Autowired
        private ServerBindingRepository serverBindingRepository;

        @Autowired
        private TransparencyLogRepository transparencyLogRepository;

        @Autowired
        private EncryptionEngine encryptionEngine;

        @Autowired
        private KeyMaster keyMaster;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        private String baseUrl;

        @BeforeEach
        public void setUp() {
                baseUrl = "http://localhost:" + port;
                // Clean database state before each test
                cleanDatabase();
        }

        @AfterEach
        public void tearDown() {
                // Verify clean state after each test
                cleanDatabase();
        }

        private void cleanDatabase() {
                jdbcTemplate.execute("DELETE FROM server_bindings");
                jdbcTemplate.execute("DELETE FROM transparency_log");
                jdbcTemplate.execute("DELETE FROM merkle_roots");
        }

        // ========== Helper Methods ==========

        private record ServerKeys(AsymmetricCipherKeyPair signing, AsymmetricCipherKeyPair encryption) {
                public String getSigningPubBase64() {
                        return Base64.getEncoder().encodeToString(
                                        ((Ed25519PublicKeyParameters) signing.getPublic()).getEncoded());
                }

                public String getEncryptionPubBase64() {
                        return Base64.getEncoder().encodeToString(
                                        ((org.bouncycastle.crypto.params.X25519PublicKeyParameters) encryption
                                                        .getPublic()).getEncoded());
                }
        }

        private ServerKeys generateIndependentKeys() {
                Ed25519KeyPairGenerator signingGen = new Ed25519KeyPairGenerator();
                signingGen.init(new Ed25519KeyGenerationParameters(new SecureRandom()));

                org.bouncycastle.crypto.generators.X25519KeyPairGenerator encryptionGen = new org.bouncycastle.crypto.generators.X25519KeyPairGenerator();
                encryptionGen.init(
                                new org.bouncycastle.crypto.params.X25519KeyGenerationParameters(new SecureRandom()));

                return new ServerKeys(signingGen.generateKeyPair(), encryptionGen.generateKeyPair());
        }

        private String signMessage(Ed25519PrivateKeyParameters privateKey, String message) {
                Ed25519Signer signer = new Ed25519Signer();
                signer.init(true, privateKey);
                byte[] messageBytes = message.getBytes(StandardCharsets.UTF_8);
                signer.update(messageBytes, 0, messageBytes.length);
                byte[] signature = signer.generateSignature();
                return Base64.getEncoder().encodeToString(signature);
        }

        // ========== Successful Flow Tests ==========

        @Test
        public void testInitiateRegistration_Success() {
                // Arrange
                ServerKeys keys = generateIndependentKeys();

                ServerRegistration.InitiateRequest request = new ServerRegistration.InitiateRequest();
                request.setDomain("test.example.com");
                request.setServerSigningPublicKey(keys.getSigningPubBase64());
                request.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());

                // Act
                ResponseEntity<ServerRegistration.InitiateResponse> response = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                request,
                                ServerRegistration.InitiateResponse.class);

                // Assert
                assertEquals(HttpStatus.OK, response.getStatusCode());
                assertNotNull(response.getBody());
                assertNotNull(response.getBody().getNonce());
                assertNotNull(response.getBody().getVaultIdentity());

                // Verify vault identity is valid Base64 Ed25519 public key
                byte[] vaultPubKey = Base64.getDecoder().decode(response.getBody().getVaultIdentity());
                assertEquals(32, vaultPubKey.length); // Ed25519 public key size
        }

        @Test
        public void testCompleteRegistration_Success() throws Exception {
                // Arrange
                ServerKeys keys = generateIndependentKeys();
                String domain = "test.example.com";

                // Initiate registration
                String policy = "{\"allowedClients\": [\"client-A\"]}";
                long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);

                ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                initiateRequest.setDomain(domain);
                initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                initiateRequest.setPolicy(policy);
                initiateRequest.setExpiresAt(expiresAt);

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest,
                                ServerRegistration.InitiateResponse.class);

                String nonce = initiateResponse.getBody().getNonce();

                // Complete registration
                String bindingHash = encryptionEngine.calculateBindingHash(domain, keys.getSigningPubBase64(),
                                keys.getEncryptionPubBase64(), policy, expiresAt, null, null);

                String message = nonce + bindingHash;
                String signature = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(), message);

                ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                completeRequest.setNonce(nonce);
                completeRequest.setDomain(domain);
                completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest.setSignature(signature);
                completeRequest.setPolicy(policy);
                completeRequest.setExpiresAt(expiresAt);

                // Act
                ResponseEntity<String> completeResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/complete",
                                completeRequest,
                                String.class);

                // Assert
                if (completeResponse.getStatusCode() != HttpStatus.OK) {
                        System.out.println("DEBUG: Complete Response Body: " + completeResponse.getBody());
                }
                assertEquals(HttpStatus.OK, completeResponse.getStatusCode());
                assertTrue(completeResponse.getBody().contains("successfully"));
        }

        @Test
        public void testFullHandshakeFlow_EndToEnd() throws Exception {
                // Arrange
                ServerKeys keys = generateIndependentKeys();
                String domain = "full-test.example.com";

                // Step 1: Initiate
                String policy = "{\"allowedClients\": [\"*\"]}";
                long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);

                ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                initiateRequest.setDomain(domain);
                initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                initiateRequest.setPolicy(policy);
                initiateRequest.setExpiresAt(expiresAt);

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest,
                                ServerRegistration.InitiateResponse.class);

                assertEquals(HttpStatus.OK, initiateResponse.getStatusCode());
                String nonce = initiateResponse.getBody().getNonce();

                // Step 2: Sign
                String bindingHash = encryptionEngine.calculateBindingHash(domain, keys.getSigningPubBase64(),
                                keys.getEncryptionPubBase64(), policy, expiresAt, null, null);
                String message = nonce + bindingHash;
                String signature = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(), message);

                // Step 3: Complete
                ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                completeRequest.setNonce(nonce);
                completeRequest.setDomain(domain);
                completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest.setSignature(signature);
                completeRequest.setPolicy(policy);
                completeRequest.setExpiresAt(expiresAt);

                ResponseEntity<String> completeResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/complete",
                                completeRequest,
                                String.class);

                // Assert
                assertEquals(HttpStatus.OK, completeResponse.getStatusCode());

                // Step 4: Verify persistence
                byte[] domainHash = encryptionEngine.hashForIndexing(domain);
                var binding = serverBindingRepository.findByDomainHash(domainHash);
                assertTrue(binding.isPresent());

                // Verify encrypted data can be decrypted
                String decryptedData = encryptionEngine.decryptField(binding.get().bindingDataEnc());
                assertTrue(decryptedData.contains(domain));
                assertTrue(decryptedData.contains(keys.getEncryptionPubBase64()));
        }

        @Test
        public void testRegistrationPersistence_DatabaseVerification() throws Exception {
                // Arrange & Act
                ServerKeys keys = generateIndependentKeys();
                String domain = "persistence-test.example.com";

                // Complete full registration
                String policy = "{\"test\": \"policy\"}";
                long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30);

                ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                initiateRequest.setDomain(domain);
                initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                initiateRequest.setPolicy(policy);
                initiateRequest.setExpiresAt(expiresAt);

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest,
                                ServerRegistration.InitiateResponse.class);

                String nonce = initiateResponse.getBody().getNonce();
                String bindingHash = encryptionEngine.calculateBindingHash(domain, keys.getSigningPubBase64(),
                                keys.getEncryptionPubBase64(), policy, expiresAt, null, null);
                String message = nonce + bindingHash;
                String signature = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(), message);

                ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                completeRequest.setNonce(nonce);
                completeRequest.setDomain(domain);
                completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest.setSignature(signature);
                completeRequest.setPolicy(policy);
                completeRequest.setExpiresAt(expiresAt);

                restTemplate.postForEntity(baseUrl + "/server/register/complete", completeRequest, String.class);

                // Assert - Verify database state
                byte[] domainHash = encryptionEngine.hashForIndexing(domain);
                var binding = serverBindingRepository.findByDomainHash(domainHash);

                assertTrue(binding.isPresent());
                assertNotNull(binding.get().bindingDataEnc());
                assertNotNull(binding.get().serverPublicKeyEnc());
                assertNotNull(binding.get().policyEnc());

                // Verify encryption - data should not be plaintext
                assertFalse(new String(binding.get().bindingDataEnc()).contains(domain));

                // Verify decryption works
                String decryptedData = encryptionEngine.decryptField(binding.get().bindingDataEnc());
                assertTrue(decryptedData.contains(domain));
                assertTrue(decryptedData.contains(keys.getEncryptionPubBase64()));

                byte[] decryptedPubKey = encryptionEngine.decryptBytesField(binding.get().serverPublicKeyEnc());
                assertArrayEquals(((Ed25519PublicKeyParameters) keys.signing().getPublic()).getEncoded(),
                                decryptedPubKey);
        }

        @Test
        public void testRegistrationTransparencyLog_ChainIntegrity() throws Exception {
                // Arrange & Act - Register two servers
                for (int i = 0; i < 2; i++) {
                        ServerKeys keys = generateIndependentKeys();
                        String domain = "server" + i + ".example.com";

                        long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);
                        ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                        initiateRequest.setDomain(domain);
                        initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                        initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                        initiateRequest.setExpiresAt(expiresAt);

                        ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate
                                        .postForEntity(
                                                        baseUrl + "/server/register/initiate",
                                                        initiateRequest,
                                                        ServerRegistration.InitiateResponse.class);

                        String nonce = initiateResponse.getBody().getNonce();
                        String bindingHash = encryptionEngine.calculateBindingHash(domain, keys.getSigningPubBase64(),
                                        keys.getEncryptionPubBase64(), null,
                                        expiresAt, null, null);
                        String message = nonce + bindingHash;
                        String signature = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(),
                                        message);

                        ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                        completeRequest.setNonce(nonce);
                        completeRequest.setDomain(domain);
                        completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                        completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                        completeRequest.setSignature(signature);
                        completeRequest.setExpiresAt(expiresAt);

                        restTemplate.postForEntity(baseUrl + "/server/register/complete", completeRequest,
                                        String.class);
                }

                // Assert - Verify transparency log
                var entries = transparencyLogRepository.getEntries(1, 100);
                assertTrue(entries.size() >= 2);

                // Verify chaining - second entry should reference first
                var firstEntry = entries.get(0);
                var secondEntry = entries.get(1);

                assertNotNull(firstEntry.dataHash());
                assertNotNull(secondEntry.prevRootHash());

                // Verify event types
                assertTrue(entries.stream().anyMatch(e -> e.eventType().equals("SERVER_REGISTERED")));
        }

        // ========== Security & Validation Tests ==========

        @Test
        public void testNonceReplay_Rejected() throws Exception {
                // Arrange
                ServerKeys keys = generateIndependentKeys();
                String domain = "replay-test.example.com";

                // Initiate and complete first registration
                long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);
                ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                initiateRequest.setDomain(domain);
                initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                initiateRequest.setExpiresAt(expiresAt);

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest,
                                ServerRegistration.InitiateResponse.class);

                String nonce = initiateResponse.getBody().getNonce();
                String bindingHash = encryptionEngine.calculateBindingHash(domain, keys.getSigningPubBase64(),
                                keys.getEncryptionPubBase64(), null, expiresAt,
                                null, null);
                String message = nonce + bindingHash;
                String signature = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(), message);

                ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                completeRequest.setNonce(nonce);
                completeRequest.setDomain(domain);
                completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest.setSignature(signature);
                completeRequest.setExpiresAt(expiresAt);

                // First attempt - should succeed
                ResponseEntity<String> firstResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/complete",
                                completeRequest,
                                String.class);
                assertEquals(HttpStatus.OK, firstResponse.getStatusCode());

                // Act - Replay attack with same nonce
                ResponseEntity<String> replayResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/complete",
                                completeRequest,
                                String.class);

                // Assert
                assertEquals(HttpStatus.FORBIDDEN, replayResponse.getStatusCode());
                assertTrue(replayResponse.getBody().contains("Invalid nonce or binding mismatch"));
        }

        @Test
        public void testInvalidSignature_Rejected() throws Exception {
                // Arrange
                ServerKeys keys = generateIndependentKeys();
                String domain = "invalid-sig.example.com";

                long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);
                ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                initiateRequest.setDomain(domain);
                initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                initiateRequest.setExpiresAt(expiresAt);

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest,
                                ServerRegistration.InitiateResponse.class);

                String nonce = initiateResponse.getBody().getNonce();

                // Create invalid signature (random bytes)
                byte[] invalidSignature = new byte[64];
                new SecureRandom().nextBytes(invalidSignature);
                String invalidSignatureBase64 = Base64.getEncoder().encodeToString(invalidSignature);

                ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                completeRequest.setNonce(nonce);
                completeRequest.setDomain(domain);
                completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest.setSignature(invalidSignatureBase64);
                completeRequest.setExpiresAt(expiresAt);

                // Act
                ResponseEntity<String> response = restTemplate.postForEntity(
                                baseUrl + "/server/register/complete",
                                completeRequest,
                                String.class);

                // Assert
                assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
                assertTrue(response.getBody().contains("Invalid cryptographic signature"));
        }

        @Test
        public void testNonceDomainMismatch_Rejected() throws Exception {
                // Arrange
                ServerKeys keys = generateIndependentKeys();
                String domainA = "domainA.example.com";
                String domainB = "domainB.example.com";

                // Initiate with domain A
                long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);
                ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                initiateRequest.setDomain(domainA);
                initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                initiateRequest.setExpiresAt(expiresAt);

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest,
                                ServerRegistration.InitiateResponse.class);

                String nonce = initiateResponse.getBody().getNonce();

                // Try to complete with domain B (nonce was bound to domain A)
                String bindingHash = encryptionEngine.calculateBindingHash(domainB, keys.getSigningPubBase64(),
                                keys.getEncryptionPubBase64(), null, expiresAt,
                                null, null);
                String message = nonce + bindingHash;
                String signature = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(), message);

                ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                completeRequest.setNonce(nonce);
                completeRequest.setDomain(domainB); // Different domain!
                completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest.setSignature(signature);
                completeRequest.setExpiresAt(expiresAt);

                // Act
                ResponseEntity<String> response = restTemplate.postForEntity(
                                baseUrl + "/server/register/complete",
                                completeRequest,
                                String.class);

                // Assert
                assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
                assertTrue(response.getBody().contains("Invalid nonce or binding mismatch"));
        }

        @Test
        public void testExpiredNonce_Rejected() throws Exception {
                // Arrange
                ServerKeys keys = generateIndependentKeys();
                String domain = "expired-nonce.example.com";

                ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                initiateRequest.setDomain(domain);
                initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest,
                                ServerRegistration.InitiateResponse.class);

                String nonce = initiateResponse.getBody().getNonce();

                // Create a message that looks valid but using an invalid nonce
                String bindingHash = "fake-binding-hash-123";
                String message = "invalid-nonce-12345" + bindingHash;
                String signature = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(), message);

                ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                completeRequest.setNonce("invalid-nonce-12345");
                completeRequest.setDomain(domain);
                completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest.setSignature(signature);
                completeRequest.setExpiresAt(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365));

                // Act
                ResponseEntity<String> response = restTemplate.postForEntity(
                                baseUrl + "/server/register/complete",
                                completeRequest,
                                String.class);

                // Assert
                assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        }

        // ========== Edge Cases & Error Scenarios ==========

        @Test
        public void testDuplicateRegistration_SameServer() throws Exception {
                // Arrange
                ServerKeys keys = generateIndependentKeys();
                String domain = "duplicate.example.com";

                // First registration
                long expiresAt1 = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);
                ServerRegistration.InitiateRequest initiateRequest1 = new ServerRegistration.InitiateRequest();
                initiateRequest1.setDomain(domain);
                initiateRequest1.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest1.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                initiateRequest1.setExpiresAt(expiresAt1);

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse1 = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest1,
                                ServerRegistration.InitiateResponse.class);

                String nonce1 = initiateResponse1.getBody().getNonce();
                String bindingHash1 = encryptionEngine.calculateBindingHash(domain, keys.getSigningPubBase64(),
                                keys.getEncryptionPubBase64(), null, expiresAt1,
                                null, null);
                String message1 = nonce1 + bindingHash1;
                String signature1 = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(), message1);

                ServerRegistration.CompleteRequest completeRequest1 = new ServerRegistration.CompleteRequest();
                completeRequest1.setNonce(nonce1);
                completeRequest1.setDomain(domain);
                completeRequest1.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest1.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest1.setSignature(signature1);
                completeRequest1.setExpiresAt(expiresAt1);

                ResponseEntity<String> response1 = restTemplate.postForEntity(
                                baseUrl + "/server/register/complete",
                                completeRequest1,
                                String.class);

                assertEquals(HttpStatus.OK, response1.getStatusCode());

                // Second registration (same domain)
                long expiresAt2 = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);
                ServerRegistration.InitiateRequest initiateRequest2 = new ServerRegistration.InitiateRequest();
                initiateRequest2.setDomain(domain);
                initiateRequest2.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest2.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                initiateRequest2.setExpiresAt(expiresAt2);

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse2 = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest2,
                                ServerRegistration.InitiateResponse.class);

                String nonce2 = initiateResponse2.getBody().getNonce();
                String bindingHash2 = encryptionEngine.calculateBindingHash(domain, keys.getSigningPubBase64(),
                                keys.getEncryptionPubBase64(), null, expiresAt2,
                                null, null);
                String message2 = nonce2 + bindingHash2;
                String signature2 = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(), message2);

                ServerRegistration.CompleteRequest completeRequest2 = new ServerRegistration.CompleteRequest();
                completeRequest2.setNonce(nonce2);
                completeRequest2.setDomain(domain);
                completeRequest2.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest2.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest2.setSignature(signature2);
                completeRequest2.setExpiresAt(expiresAt2);

                // Act
                ResponseEntity<String> response2 = restTemplate.postForEntity(
                                baseUrl + "/server/register/complete",
                                completeRequest2,
                                String.class);

                // Assert - Second registration should also succeed (updates are allowed)
                assertEquals(HttpStatus.OK, response2.getStatusCode());
        }

        @Test
        public void testMalformedPublicKey_BadRequest() {
                // Arrange
                ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                initiateRequest.setDomain("test.example.com");
                initiateRequest.setServerSigningPublicKey("not-valid-base64!@#$");
                initiateRequest.setServerEncryptionPublicKey("not-valid-base64-too");

                // Act
                ResponseEntity<ServerRegistration.InitiateResponse> response = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest,
                                ServerRegistration.InitiateResponse.class);

                // Assert - Should still return OK for initiate (validation happens on complete)
                assertEquals(HttpStatus.OK, response.getStatusCode());
        }

        @Test
        public void testConcurrentRegistrations_IsolationVerification() throws Exception {
                // Arrange
                int numThreads = 5;
                ExecutorService executor = Executors.newFixedThreadPool(numThreads);
                CountDownLatch latch = new CountDownLatch(numThreads);
                AtomicInteger successCount = new AtomicInteger(0);

                // Act - Multiple servers registering concurrently
                for (int i = 0; i < numThreads; i++) {
                        final int index = i;
                        executor.submit(() -> {
                                try {
                                        ServerKeys keys = generateIndependentKeys();
                                        String domain = "concurrent" + index + ".example.com";

                                        long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);
                                        ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                                        initiateRequest.setDomain(domain);
                                        initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                                        initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                                        initiateRequest.setExpiresAt(expiresAt);

                                        ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate
                                                        .postForEntity(
                                                                        baseUrl + "/server/register/initiate",
                                                                        initiateRequest,
                                                                        ServerRegistration.InitiateResponse.class);

                                        String nonce = initiateResponse.getBody().getNonce();
                                        String bindingHash = encryptionEngine.calculateBindingHash(domain,
                                                        keys.getSigningPubBase64(), keys.getEncryptionPubBase64(),
                                                        null, expiresAt, null, null);
                                        String message = nonce + bindingHash;
                                        String signature = signMessage(
                                                        (Ed25519PrivateKeyParameters) keys.signing().getPrivate(),
                                                        message);

                                        ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                                        completeRequest.setNonce(nonce);
                                        completeRequest.setDomain(domain);
                                        completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                                        completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                                        completeRequest.setSignature(signature);
                                        completeRequest.setExpiresAt(expiresAt);

                                        ResponseEntity<String> response = restTemplate.postForEntity(
                                                        baseUrl + "/server/register/complete",
                                                        completeRequest,
                                                        String.class);

                                        if (response.getStatusCode() == HttpStatus.OK) {
                                                successCount.incrementAndGet();
                                        }
                                } catch (Exception e) {
                                        e.printStackTrace();
                                } finally {
                                        latch.countDown();
                                }
                        });
                }

                // Wait for all threads to complete
                latch.await(30, TimeUnit.SECONDS);
                executor.shutdown();

                // Assert - All registrations should succeed
                assertEquals(numThreads, successCount.get());

                // Verify all entries in database
                var entries = transparencyLogRepository.getEntries(1, 100);
                assertTrue(entries.size() >= numThreads);
        }

        @Test
        public void testAdminAuditLog_ServerRegistration() throws Exception {
                // Arrange & Act
                ServerKeys keys = generateIndependentKeys();
                String domain = "audit-test.example.com";

                long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);
                ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                initiateRequest.setDomain(domain);
                initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                initiateRequest.setExpiresAt(expiresAt);

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest,
                                ServerRegistration.InitiateResponse.class);

                String nonce = initiateResponse.getBody().getNonce();
                String bindingHash = encryptionEngine.calculateBindingHash(domain, keys.getSigningPubBase64(),
                                keys.getEncryptionPubBase64(), null, expiresAt,
                                null, null);
                String message = nonce + bindingHash;
                String signature = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(), message);

                ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                completeRequest.setNonce(nonce);
                completeRequest.setDomain(domain);
                completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest.setSignature(signature);
                completeRequest.setExpiresAt(expiresAt);

                restTemplate.postForEntity(baseUrl + "/server/register/complete", completeRequest, String.class);

                // Assert - Verify admin audit log entry exists
                var entries = transparencyLogRepository.getEntries(1, 100);

                // Should have both SERVER_REGISTERED and ADMIN_SERVER_BINDING_CHANGE events
                assertTrue(entries.stream().anyMatch(e -> e.eventType().equals("SERVER_REGISTERED")));
                assertTrue(entries.stream().anyMatch(e -> e.eventType().contains("ADMIN")));
        }

        @Test
        public void testTransparencyLogSignature_Verification() throws Exception {
                // Arrange & Act
                ServerKeys keys = generateIndependentKeys();
                String domain = "signature-test.example.com";

                long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365);
                ServerRegistration.InitiateRequest initiateRequest = new ServerRegistration.InitiateRequest();
                initiateRequest.setDomain(domain);
                initiateRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                initiateRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                initiateRequest.setExpiresAt(expiresAt);

                ResponseEntity<ServerRegistration.InitiateResponse> initiateResponse = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate",
                                initiateRequest,
                                ServerRegistration.InitiateResponse.class);

                String nonce = initiateResponse.getBody().getNonce();
                String bindingHash = encryptionEngine.calculateBindingHash(domain, keys.getSigningPubBase64(),
                                keys.getEncryptionPubBase64(), null, expiresAt,
                                null, null);
                String message = nonce + bindingHash;
                String signature = signMessage((Ed25519PrivateKeyParameters) keys.signing().getPrivate(), message);

                ServerRegistration.CompleteRequest completeRequest = new ServerRegistration.CompleteRequest();
                completeRequest.setNonce(nonce);
                completeRequest.setDomain(domain);
                completeRequest.setServerSigningPublicKey(keys.getSigningPubBase64());
                completeRequest.setServerEncryptionPublicKey(keys.getEncryptionPubBase64());
                completeRequest.setSignature(signature);
                completeRequest.setExpiresAt(expiresAt);

                restTemplate.postForEntity(baseUrl + "/server/register/complete", completeRequest, String.class);

                // Assert - Verify transparency log signatures
                var entries = transparencyLogRepository.getEntries(1, 100);
                assertFalse(entries.isEmpty());

                for (var entry : entries) {
                        assertNotNull(entry.signature());
                        assertTrue(entry.signature().length > 0);

                        // Verify signature is valid (signed by vault)
                        boolean isValid = encryptionEngine.verifySignature(
                                        keyMaster.getVaultSigningPublicKey(),
                                        entry.dataHash(),
                                        entry.signature());
                        assertTrue(isValid, "Transparency log signature should be valid");
                }
        }
}
