package com.zerotrust.server.integration;

import com.zerotrust.server.model.vault.VaultRegistrationCompleteRequest;
import com.zerotrust.server.model.vault.VaultRegistrationInitiateRequest;
import com.zerotrust.server.model.vault.VaultRegistrationInitiateResponse;
import com.zerotrust.server.service.MockVaultAuthority;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator;
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public class ServerRegistrationIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private MockVaultAuthority vaultAuthority;

    @Test
    void testFullRegistrationFlow() throws Exception {
        // 1. Generate Server Ed25519 Keypair
        Ed25519KeyPairGenerator generator = new Ed25519KeyPairGenerator();
        generator.init(new Ed25519KeyGenerationParameters(new SecureRandom()));
        AsymmetricCipherKeyPair serverKeyPair = generator.generateKeyPair();
        Ed25519PrivateKeyParameters privateKey = (Ed25519PrivateKeyParameters) serverKeyPair.getPrivate();
        String serverSigningPubKeyBase64 = Base64.getEncoder().encodeToString(
                ((org.bouncycastle.crypto.params.Ed25519PublicKeyParameters) serverKeyPair.getPublic()).getEncoded());

        // 2. Initiate Registration
        VaultRegistrationInitiateRequest initiateRequest = VaultRegistrationInitiateRequest.builder()
                .domain("example.com")
                .serverSigningPublicKey(serverSigningPubKeyBase64)
                .serverEncryptionPublicKey(Base64.getEncoder().encodeToString(new byte[32])) // Mock X25519
                .policy("null")
                .expiresAt(System.currentTimeMillis() + 1000000)
                .supportedTlsVersions(Arrays.asList("TLSv1.3"))
                .supportedCipherSuites(Arrays.asList("TLS_AES_256_GCM_SHA384"))
                .build();

        ResponseEntity<VaultRegistrationInitiateResponse> initiateResponse = restTemplate.postForEntity(
                "/server/register/initiate",
                initiateRequest,
                VaultRegistrationInitiateResponse.class);

        assertEquals(HttpStatus.OK, initiateResponse.getStatusCode());
        assertNotNull(initiateResponse.getBody());
        String nonce = initiateResponse.getBody().getNonce();
        assertNotNull(nonce);

        // 3. Complete Registration
        // A. Calculate Binding Hash (mirroring Vault's logic)
        String bindingHash = vaultAuthority.calculateBindingHash(initiateRequest);

        // B. Sign Message (nonce + bindingHash)
        String message = nonce + bindingHash;
        byte[] messageBytes = message.getBytes(StandardCharsets.UTF_8);
        Ed25519Signer signer = new Ed25519Signer();
        signer.init(true, privateKey);
        signer.update(messageBytes, 0, messageBytes.length);
        byte[] signature = signer.generateSignature();
        String signatureBase64 = Base64.getEncoder().encodeToString(signature);

        // C. Call Complete Endpoint
        VaultRegistrationCompleteRequest completeRequest = VaultRegistrationCompleteRequest.builder()
                .domain(initiateRequest.getDomain())
                .serverSigningPublicKey(initiateRequest.getServerSigningPublicKey())
                .serverEncryptionPublicKey(initiateRequest.getServerEncryptionPublicKey())
                .policy(initiateRequest.getPolicy())
                .expiresAt(initiateRequest.getExpiresAt())
                .supportedTlsVersions(initiateRequest.getSupportedTlsVersions())
                .supportedCipherSuites(initiateRequest.getSupportedCipherSuites())
                .nonce(nonce)
                .signature(signatureBase64)
                .build();

        ResponseEntity<String> completeResponse = restTemplate.postForEntity(
                "/server/register/complete",
                completeRequest,
                String.class);

        assertEquals(HttpStatus.OK, completeResponse.getStatusCode());
        assertEquals("Registration successful", completeResponse.getBody());
        assertTrue(vaultAuthority.isDomainRegistered("example.com"));
    }

    @Test
    void testRegistrationFailureWithInvalidSignature() {
        VaultRegistrationInitiateRequest initiateRequest = VaultRegistrationInitiateRequest.builder()
                .domain("fail.com")
                .serverSigningPublicKey(Base64.getEncoder().encodeToString(new byte[32]))
                .serverEncryptionPublicKey(Base64.getEncoder().encodeToString(new byte[32]))
                .policy("null")
                .expiresAt(System.currentTimeMillis() + 1000000)
                .supportedTlsVersions(Collections.singletonList("TLSv1.3"))
                .supportedCipherSuites(Collections.singletonList("TLS_AES_256_GCM_SHA384"))
                .build();

        ResponseEntity<VaultRegistrationInitiateResponse> initiateResponse = restTemplate.postForEntity(
                "/server/register/initiate",
                initiateRequest,
                VaultRegistrationInitiateResponse.class);

        String nonce = initiateResponse.getBody().getNonce();

        VaultRegistrationCompleteRequest completeRequest = VaultRegistrationCompleteRequest.builder()
                .domain(initiateRequest.getDomain())
                .serverSigningPublicKey(initiateRequest.getServerSigningPublicKey())
                .serverEncryptionPublicKey(initiateRequest.getServerEncryptionPublicKey())
                .policy(initiateRequest.getPolicy())
                .expiresAt(initiateRequest.getExpiresAt())
                .supportedTlsVersions(initiateRequest.getSupportedTlsVersions())
                .supportedCipherSuites(initiateRequest.getSupportedCipherSuites())
                .nonce(nonce)
                .signature(Base64.getEncoder().encodeToString(new byte[64])) // Invalid signature
                .build();

        ResponseEntity<String> completeResponse = restTemplate.postForEntity(
                "/server/register/complete",
                completeRequest,
                String.class);

        assertEquals(HttpStatus.BAD_REQUEST, completeResponse.getStatusCode());
        assertFalse(vaultAuthority.isDomainRegistered("fail.com"));
    }
}
