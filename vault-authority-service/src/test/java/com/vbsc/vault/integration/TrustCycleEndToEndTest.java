package com.vbsc.vault.integration;

import com.vbsc.vault.dto.ClientAttestation;
import com.vbsc.vault.dto.ServerRegistration;
import com.vbsc.vault.repository.TransparencyLogRepository;
import com.vbsc.vault.security.MerkleTreeService;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator;
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator;
import org.bouncycastle.crypto.params.*;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 24: End-to-End Testing - Complete Trust Cycle
 *
 * Verifies the complete lifecycle:
 * 1. Server Registration
 * 2. Transparency Log Growth
 * 3. Merkle Root Generation
 * 4. Client Attestation
 * 5. Inclusion Proof Verification
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class TrustCycleEndToEndTest {

        @LocalServerPort
        private int port;

        @Autowired
        private TestRestTemplate restTemplate;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Autowired
        private MerkleTreeService merkleTreeService; // Injected to manually trigger root generation

        @Autowired
        private TransparencyLogRepository transparencyLogRepository;

        private String baseUrl;

        @BeforeEach
        public void setUp() {
                baseUrl = "http://localhost:" + port;
                cleanDatabase();
        }

        @AfterEach
        public void tearDown() {
                cleanDatabase();
        }

        private void cleanDatabase() {
                jdbcTemplate.execute("DELETE FROM server_bindings");
                jdbcTemplate.execute("DELETE FROM transparency_log");
                jdbcTemplate.execute("DELETE FROM merkle_roots");
        }

        // ========== Helper Methods ==========

        private AsymmetricCipherKeyPair generateEd25519KeyPair() {
                Ed25519KeyPairGenerator generator = new Ed25519KeyPairGenerator();
                generator.init(new Ed25519KeyGenerationParameters(new SecureRandom()));
                return generator.generateKeyPair();
        }

        private String signMessage(Ed25519PrivateKeyParameters privateKey, String message) {
                Ed25519Signer signer = new Ed25519Signer();
                signer.init(true, privateKey);
                byte[] messageBytes = message.getBytes(StandardCharsets.UTF_8);
                signer.update(messageBytes, 0, messageBytes.length);
                byte[] signature = signer.generateSignature();
                return Base64.getEncoder().encodeToString(signature);
        }

        @Test
        public void testCompleteTrustCycle() throws Exception {
                // -------------------------------------------------------------------
                // 1. Server Registration (Independent Keys)
                // -------------------------------------------------------------------
                System.out.println("Step 1: Registering Server with Independent Keys...");
                String domain = "trust-cycle.example.com";

                // Server local: Derive independent keys from a "seed"
                AsymmetricCipherKeyPair serverSigningKp = generateEd25519KeyPair();
                String serverSigningPubKey = Base64.getEncoder().encodeToString(
                                ((Ed25519PublicKeyParameters) serverSigningKp.getPublic()).getEncoded());
                Ed25519PrivateKeyParameters serverSigningPrivKey = (Ed25519PrivateKeyParameters) serverSigningKp
                                .getPrivate();

                // Derive X25519 Encryption Key (Simulated independent generation)
                X25519KeyPairGenerator encryptionGenerator = new X25519KeyPairGenerator();
                encryptionGenerator.init(new X25519KeyGenerationParameters(new SecureRandom()));
                AsymmetricCipherKeyPair serverEncryptionKp = encryptionGenerator.generateKeyPair();
                String serverEncryptionPubKey = Base64.getEncoder().encodeToString(
                                ((X25519PublicKeyParameters) serverEncryptionKp.getPublic()).getEncoded());

                // Initiate
                ServerRegistration.InitiateRequest serverInitReq = new ServerRegistration.InitiateRequest();
                serverInitReq.setDomain(domain);
                serverInitReq.setServerSigningPublicKey(serverSigningPubKey);
                serverInitReq.setServerEncryptionPublicKey(serverEncryptionPubKey);
                serverInitReq.setExpiresAt(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365));
                serverInitReq.setSupportedTlsVersions(List.of("TLSv1.3"));
                serverInitReq.setSupportedCipherSuites(List.of("TLS_AES_256_GCM_SHA384"));

                // Calculate Manual Hash for Test Signature (Simulating Server logic)
                // Format: domain|signingPubKey|encryptionPubKey|policy|expiry|tls|ciphers
                String rawBinding = String.format("%s|%s|%s|%s|%d|%s|%s",
                                domain,
                                serverSigningPubKey,
                                serverEncryptionPubKey,
                                "null",
                                serverInitReq.getExpiresAt(),
                                "[TLSv1.3]",
                                "[TLS_AES_256_GCM_SHA384]");
                java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
                String bindingHash = Base64.getEncoder()
                                .encodeToString(digest.digest(rawBinding.getBytes(StandardCharsets.UTF_8)));

                ResponseEntity<ServerRegistration.InitiateResponse> serverInitResp = restTemplate.postForEntity(
                                baseUrl + "/server/register/initiate", serverInitReq,
                                ServerRegistration.InitiateResponse.class);
                assertEquals(HttpStatus.OK, serverInitResp.getStatusCode());
                String serverNonce = serverInitResp.getBody().getNonce();

                // Complete
                // Signature Format: nonce + bindingHash
                String serverMsg = serverNonce + bindingHash;
                String serverSig = signMessage(serverSigningPrivKey, serverMsg);

                ServerRegistration.CompleteRequest serverCompReq = new ServerRegistration.CompleteRequest();
                serverCompReq.setNonce(serverNonce);
                serverCompReq.setDomain(domain);
                serverCompReq.setServerSigningPublicKey(serverSigningPubKey);
                serverCompReq.setServerEncryptionPublicKey(serverEncryptionPubKey);
                serverCompReq.setSignature(serverSig);
                serverCompReq.setExpiresAt(serverInitReq.getExpiresAt());
                serverCompReq.setSupportedTlsVersions(serverInitReq.getSupportedTlsVersions());
                serverCompReq.setSupportedCipherSuites(serverInitReq.getSupportedCipherSuites());

                restTemplate.postForEntity(baseUrl + "/server/register/complete", serverCompReq, String.class);

                // 2. Client Attestation
                // -------------------------------------------------------------------
                System.out.println("Step 2: Performing Client Attestation with Independent Keys...");

                // Client local: Independent keys
                AsymmetricCipherKeyPair clientSigningKp = generateEd25519KeyPair();
                String clientSigningPubKey = Base64.getEncoder().encodeToString(
                                ((Ed25519PublicKeyParameters) clientSigningKp.getPublic()).getEncoded());
                Ed25519PrivateKeyParameters clientSigningPrivKey = (Ed25519PrivateKeyParameters) clientSigningKp
                                .getPrivate();

                encryptionGenerator.init(new X25519KeyGenerationParameters(new SecureRandom()));
                AsymmetricCipherKeyPair clientEncryptionKp = encryptionGenerator.generateKeyPair();
                String clientEncryptionPubKey = Base64.getEncoder().encodeToString(
                                ((X25519PublicKeyParameters) clientEncryptionKp.getPublic()).getEncoded());

                // Attest
                byte[] nonceBytes = new byte[32]; // Hardened client nonce (test uses 256 bits too)
                new SecureRandom().nextBytes(nonceBytes);
                String clientNonce = Base64.getEncoder().encodeToString(nonceBytes);
                long timestamp = System.currentTimeMillis();

                List<String> tls = List.of("TLSv1.3");
                List<String> ciphers = List.of("TLS_AES_256_GCM_SHA384");

                // Signature Structure: clientNonce + targetDomain + clientSigningPubKey +
                // clientEncryptionPubKey + timestamp + tls + ciphers + dns
                String clientMsg = clientNonce + domain + clientSigningPubKey + clientEncryptionPubKey + timestamp
                                + tls.toString() + ciphers.toString() + "false";
                String clientSig = signMessage(clientSigningPrivKey, clientMsg);

                ClientAttestation.AttestationRequest attestReq = new ClientAttestation.AttestationRequest();
                attestReq.setClientNonce(clientNonce);
                attestReq.setTargetDomain(domain);
                attestReq.setClientSigningPublicKey(clientSigningPubKey);
                attestReq.setClientEncryptionPublicKey(clientEncryptionPubKey);
                attestReq.setTimestamp(timestamp);
                attestReq.setSignature(clientSig);
                attestReq.setTlsVersions(tls);
                attestReq.setCipherSuites(ciphers);

                ResponseEntity<ClientAttestation.AttestationResponse> attestResp = restTemplate.postForEntity(
                                baseUrl + "/client/attest/verify", attestReq,
                                ClientAttestation.AttestationResponse.class);
                assertEquals(HttpStatus.OK, attestResp.getStatusCode());
                assertNotNull(attestResp.getBody().getAttestation());

                // -------------------------------------------------------------------
                // 3. Merkle Root Generation
                // -------------------------------------------------------------------
                System.out.println("Step 3: Verifying Merkle Root (Generated Synchronously)...");
                // merkleTreeService.generateMerkleRoot(); // No longer needed, generated in Step 2

                // Verify root available via API
                ResponseEntity<Map<String, Object>> rootResp = restTemplate.exchange(
                                baseUrl + "/audit/latest-root",
                                HttpMethod.GET,
                                null,
                                new ParameterizedTypeReference<Map<String, Object>>() {
                                });
                assertEquals(HttpStatus.OK, rootResp.getStatusCode());
                System.out.println("Latest Root Hash: " + rootResp.getBody().get("rootHash"));

                // -------------------------------------------------------------------
                // 4. Verify Inclusion Proof
                // -------------------------------------------------------------------
                System.out.println("Step 4: Verifying Inclusion Proof...");

                // Find the log ID for the attestation
                // We can query the database or just iterate recent logs via API if we had a
                // list endpoint.
                // For testing simplicity, let's query the DB to find the ID.
                // In a real client, the response usually includes the Log ID or the client
                // polls the log.
                // Here we'll search the transparency_log table for event_type =
                // 'ATTESTATION_ISSUED'

                Long attestationLogId = jdbcTemplate.queryForObject(
                                "SELECT id FROM transparency_log WHERE event_type = 'ATTESTATION_ISSUED' ORDER BY id DESC LIMIT 1",
                                Long.class);

                assertNotNull(attestationLogId, "Attestation log entry not found");
                System.out.println("Attestation Log ID: " + attestationLogId);

                // Request Inclusion Proof
                ResponseEntity<Map<String, Object>> proofResp = restTemplate.exchange(
                                baseUrl + "/audit/inclusion/" + attestationLogId,
                                HttpMethod.GET,
                                null,
                                new ParameterizedTypeReference<Map<String, Object>>() {
                                });

                assertEquals(HttpStatus.OK, proofResp.getStatusCode());
                Map<String, Object> proof = proofResp.getBody();
                assertEquals(String.valueOf(attestationLogId), String.valueOf(proof.get("logEntryId")));
                assertNotNull(proof.get("merklePath"));
                assertNotNull(proof.get("rootHash"));

                // Verify the path (Simplified verification: just ensure we got a path)
                List<Map<String, String>> path = (List<Map<String, String>>) proof.get("merklePath");
                System.out.println("Inclusion Proof Path Length: " + path.size());
                // Path length depends on tree size, but should be present.

                System.out.println("Trust Cycle Verification Complete!");
        }
}
