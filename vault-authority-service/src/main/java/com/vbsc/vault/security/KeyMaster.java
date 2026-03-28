package com.vbsc.vault.security;

import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.agreement.X25519Agreement;
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator;
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator;
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters;
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters;
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters;
import org.bouncycastle.crypto.params.X25519PublicKeyParameters;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.security.SecureRandom;
import java.security.Security;
import java.util.Arrays;

/**
 * KeyMaster
 *
 * Central authority for Vault cryptographic material.
 * - Ed25519: identity & signatures
 * - X25519: ECDH encryption
 * - AES-256-GCM: at-rest encryption
 */
@Service
public class KeyMaster {

    static {
        Security.addProvider(new BouncyCastleProvider());
    }

    private Ed25519PrivateKeyParameters signingPrivateKey;
    private Ed25519PublicKeyParameters signingPublicKey;

    private X25519PrivateKeyParameters encryptionPrivateKey;
    private X25519PublicKeyParameters encryptionPublicKey;

    private byte[] dataEncryptionKey;

    @PostConstruct
    public void init() {
        String masterKey = System.getenv("VAULT_MASTER_KEY");
        if (masterKey == null || masterKey.isBlank()) {
            // Fallback for development/testing if not explicitly blocked
            masterKey = System.getProperty("VAULT_MASTER_KEY_FALLBACK", "dev-master-key-change-me");
            System.err.println("WARNING: VAULT_MASTER_KEY not set. Using fallback key.");
            System.err.println("THIS IS ONLY ACCEPTABLE FOR DEVELOPMENT OR TESTING.");
        }

        try {
            loadOrGenerateKeys(masterKey);
            deriveDataEncryptionKey(masterKey);
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize KeyMaster: Identity unlock failed.", e);
        }
    }

    private void loadOrGenerateKeys(String masterKey) throws Exception {
        // 1. Handle Signing Key (Persistent Root Identity)
        java.io.File signingFile = new java.io.File("vault.signing.bin");
        if (signingFile.exists()) {
            loadSigningKey(signingFile);
        } else {
            generateSigningKey();
            saveSigningKey(signingFile);
        }

        // 2. Handle Encryption Identity (Master-Key Protected)
        java.io.File encryptionFile = new java.io.File("vault.identity");
        if (encryptionFile.exists()) {
            try {
                loadEncryptionKeys(encryptionFile, masterKey);
            } catch (Exception e) {
                // If encryption identity is locked/corrupted, regenerate it but KEEP signing key
                System.err.println("⚠️ Vault Encryption Identity lock failed. Regenerating encryption keys...");
                generateEncryptionKeys();
                saveEncryptionKeys(encryptionFile, masterKey);
            }
        } else {
            generateEncryptionKeys();
            saveEncryptionKeys(encryptionFile, masterKey);
        }
    }

    private void saveSigningKey(java.io.File file) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        java.io.DataOutputStream dos = new java.io.DataOutputStream(bos);
        byte[] priv = signingPrivateKey.getEncoded();
        byte[] pub = signingPublicKey.getEncoded();
        dos.writeInt(priv.length);
        dos.write(priv);
        dos.writeInt(pub.length);
        dos.write(pub);
        java.nio.file.Files.write(file.toPath(), bos.toByteArray());
    }

    private void loadSigningKey(java.io.File file) throws Exception {
        byte[] data = java.nio.file.Files.readAllBytes(file.toPath());
        java.io.DataInputStream dis = new java.io.DataInputStream(new java.io.ByteArrayInputStream(data));
        byte[] priv = new byte[dis.readInt()];
        dis.readFully(priv);
        byte[] pub = new byte[dis.readInt()];
        dis.readFully(pub);
        this.signingPrivateKey = new Ed25519PrivateKeyParameters(priv, 0);
        this.signingPublicKey = new Ed25519PublicKeyParameters(pub, 0);
    }

    private void saveEncryptionKeys(java.io.File file, String masterKey) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        java.io.DataOutputStream dos = new java.io.DataOutputStream(bos);
        byte[] priv = encryptionPrivateKey.getEncoded();
        byte[] pub = encryptionPublicKey.getEncoded();
        dos.writeInt(priv.length);
        dos.write(priv);
        dos.writeInt(pub.length);
        dos.write(pub);
        
        byte[] encrypted = encryptKek(bos.toByteArray(), masterKey);
        java.nio.file.Files.write(file.toPath(), encrypted);
    }

    private void loadEncryptionKeys(java.io.File file, String masterKey) throws Exception {
        byte[] encrypted = java.nio.file.Files.readAllBytes(file.toPath());
        byte[] rawData = decryptKek(encrypted, masterKey);
        java.io.DataInputStream dis = new java.io.DataInputStream(new java.io.ByteArrayInputStream(rawData));
        byte[] priv = new byte[dis.readInt()];
        dis.readFully(priv);
        byte[] pub = new byte[dis.readInt()];
        dis.readFully(pub);
        this.encryptionPrivateKey = new X25519PrivateKeyParameters(priv, 0);
        this.encryptionPublicKey = new X25519PublicKeyParameters(pub, 0);
    }

    // ---- KEK (Key Encryption Key) Logic ----

    private byte[] encryptKek(byte[] plaintext, String masterKey) throws Exception {
        // 1. Generate Salt
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);

        // 2. Derive Key (PBKDF2)
        javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(masterKey.toCharArray(), salt, 65536, 256);
        javax.crypto.SecretKeyFactory factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] keyBytes = factory.generateSecret(spec).getEncoded();
        javax.crypto.SecretKey secretKey = new javax.crypto.spec.SecretKeySpec(keyBytes, "AES");

        // 3. Encrypt (AES-GCM)
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        javax.crypto.spec.GCMParameterSpec gcmSpec = new javax.crypto.spec.GCMParameterSpec(128, iv);
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, secretKey, gcmSpec);
        byte[] ciphertext = cipher.doFinal(plaintext);

        // 4. Pack: [Salt(16) | IV(12) | Ciphertext]
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        bos.write(salt);
        bos.write(iv);
        bos.write(ciphertext);
        return bos.toByteArray();
    }

    private byte[] decryptKek(byte[] packed, String masterKey) throws Exception {
        if (packed.length < 28)
            throw new SecurityException("Invalid key file format");

        java.io.ByteArrayInputStream bis = new java.io.ByteArrayInputStream(packed);
        byte[] salt = new byte[16];
        bis.read(salt);
        byte[] iv = new byte[12];
        bis.read(iv);
        byte[] ciphertext = bis.readAllBytes();

        // Regenerate Key
        javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(masterKey.toCharArray(), salt, 65536, 256);
        javax.crypto.SecretKeyFactory factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] keyBytes = factory.generateSecret(spec).getEncoded();
        javax.crypto.SecretKey secretKey = new javax.crypto.spec.SecretKeySpec(keyBytes, "AES");

        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        javax.crypto.spec.GCMParameterSpec gcmSpec = new javax.crypto.spec.GCMParameterSpec(128, iv);
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, secretKey, gcmSpec);

        return cipher.doFinal(ciphertext);
    }


    private void generateSigningKey() {
        SecureRandom random = new SecureRandom();
        Ed25519KeyPairGenerator signingGenerator = new Ed25519KeyPairGenerator();
        signingGenerator.init(new Ed25519KeyGenerationParameters(random));
        AsymmetricCipherKeyPair signingKp = signingGenerator.generateKeyPair();
        this.signingPrivateKey = (Ed25519PrivateKeyParameters) signingKp.getPrivate();
        this.signingPublicKey = (Ed25519PublicKeyParameters) signingKp.getPublic();
    }

    private void generateEncryptionKeys() {
        SecureRandom random = new SecureRandom();
        X25519KeyPairGenerator encryptionGenerator = new X25519KeyPairGenerator();
        encryptionGenerator.init(new X25519KeyGenerationParameters(random));
        AsymmetricCipherKeyPair encryptionKp = encryptionGenerator.generateKeyPair();
        this.encryptionPrivateKey = (X25519PrivateKeyParameters) encryptionKp.getPrivate();
        this.encryptionPublicKey = (X25519PublicKeyParameters) encryptionKp.getPublic();
    }

    private void deriveDataEncryptionKey(String masterKey) throws Exception {
        // Deterministic derivation from master key for persistent at-rest encryption
        byte[] salt = "vault-at-rest-v1".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(masterKey.toCharArray(), salt, 100000, 256);
        javax.crypto.SecretKeyFactory factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        this.dataEncryptionKey = factory.generateSecret(spec).getEncoded();
    }

    // ================== PUBLIC IDENTITY ==================

    /**
     * Vault signing public key (Ed25519).
     * Safe to expose publicly.
     */
    public byte[] getVaultSigningPublicKey() {
        return signingPublicKey.getEncoded();
    }

    /**
     * Vault encryption public key (X25519).
     * Safe to expose publicly.
     */
    public byte[] getVaultEncryptionPublicKey() {
        return encryptionPublicKey.getEncoded();
    }

    // ================== INTERNAL USE ONLY ==================

    /**
     * Vault encryption private key (X25519).
     * Used internally for ECDH.
     */
    public X25519PrivateKeyParameters getVaultEncryptionPrivateKey() {
        return encryptionPrivateKey;
    }

    /**
     * Derive shared secret using X25519 ECDH.
     */
    public byte[] deriveSharedSecret(byte[] clientPublicKeyRaw) {
        X25519PublicKeyParameters clientPub = new X25519PublicKeyParameters(clientPublicKeyRaw, 0);

        X25519Agreement agreement = new X25519Agreement();
        agreement.init(encryptionPrivateKey);

        byte[] secret = new byte[agreement.getAgreementSize()];
        agreement.calculateAgreement(clientPub, secret, 0);
        return secret;
    }

    /**
     * Sign data using Vault signing key (Ed25519).
     */
    public byte[] sign(byte[] data) {
        org.bouncycastle.crypto.signers.Ed25519Signer signer = new org.bouncycastle.crypto.signers.Ed25519Signer();
        signer.init(true, signingPrivateKey);
        signer.update(data, 0, data.length);
        return signer.generateSignature();
    }

    // ================== AT-REST ENCRYPTION ==================

    public byte[] encryptAtRest(byte[] plaintext) throws Exception {
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);

        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding", "BC");
        javax.crypto.spec.SecretKeySpec keySpec = new javax.crypto.spec.SecretKeySpec(dataEncryptionKey, "AES");
        javax.crypto.spec.GCMParameterSpec gcmSpec = new javax.crypto.spec.GCMParameterSpec(128, iv);

        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, keySpec, gcmSpec);
        byte[] ciphertext = cipher.doFinal(plaintext);

        byte[] result = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, result, 0, iv.length);
        System.arraycopy(ciphertext, 0, result, iv.length, ciphertext.length);

        return result;
    }

    public byte[] decryptAtRest(byte[] encryptedData) throws Exception {
        byte[] iv = Arrays.copyOfRange(encryptedData, 0, 12);
        byte[] ciphertext = Arrays.copyOfRange(encryptedData, 12, encryptedData.length);

        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding", "BC");
        javax.crypto.spec.SecretKeySpec keySpec = new javax.crypto.spec.SecretKeySpec(dataEncryptionKey, "AES");
        javax.crypto.spec.GCMParameterSpec gcmSpec = new javax.crypto.spec.GCMParameterSpec(128, iv);

        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, keySpec, gcmSpec);
        return cipher.doFinal(ciphertext);
    }

    // ================== SHUTDOWN ==================

    @PreDestroy
    public void shutdown() {
        zeroizeMemory();
    }

    private void zeroizeMemory() {
        if (dataEncryptionKey != null) {
            Arrays.fill(dataEncryptionKey, (byte) 0);
        }
        // BouncyCastle key objects rely on GC; nothing else to wipe safely here
    }
}
