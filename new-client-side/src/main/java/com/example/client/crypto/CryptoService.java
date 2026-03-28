package com.example.client.crypto;

import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.params.HKDFParameters;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters;
import org.bouncycastle.crypto.params.X25519PublicKeyParameters;
import org.bouncycastle.crypto.util.PublicKeyFactory;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.*;

@Service
public class CryptoService {

    static {
        Security.addProvider(new BouncyCastleProvider());
    }

    private static final String AES_ALGO = "AES/GCM/NoPadding";
    private static final int TAG_LENGTH_BIT = 128;
    private static final int IV_LENGTH_BYTE = 12;

    public byte[] sign(byte[] data, PrivateKey privateKey) throws Exception {
        Signature signature = Signature.getInstance("Ed25519", "BC");
        signature.initSign(privateKey);
        signature.update(data);
        return signature.sign();
    }

    public boolean verify(byte[] data, byte[] sigBytes, PublicKey publicKey) throws Exception {
        Signature signature = Signature.getInstance("Ed25519", "BC");
        signature.initVerify(publicKey);
        signature.update(data);
        return signature.verify(sigBytes);
    }

    public boolean verifyWithRawKey(byte[] data, byte[] sigBytes, byte[] rawPubKey) {
        try {
            Ed25519PublicKeyParameters pubKeyParams = new Ed25519PublicKeyParameters(rawPubKey, 0);
            org.bouncycastle.crypto.signers.Ed25519Signer signer = new org.bouncycastle.crypto.signers.Ed25519Signer();
            signer.init(false, pubKeyParams);
            signer.update(data, 0, data.length);
            return signer.verifySignature(sigBytes);
        } catch (Exception e) {
            return false;
        }
    }

    public byte[] generateX25519SharedSecret(PrivateKey privateKey, PublicKey publicKey) throws Exception {
        KeyAgreement keyAgreement = KeyAgreement.getInstance("X25519", "BC");
        keyAgreement.init(privateKey);
        keyAgreement.doPhase(publicKey, true);
        return keyAgreement.generateSecret();
    }

    public byte[] generateSharedSecretFromRaw(PrivateKey privateKey, byte[] remotePubKeyRaw) throws Exception {
        X25519PublicKeyParameters pubKeyParams = new X25519PublicKeyParameters(remotePubKeyRaw, 0);

        // Convert lightweight params back to JCA for KeyAgreement (or use BC
        // lightweight agreement)
        // Using BC lightweight is easier here
        org.bouncycastle.crypto.agreement.X25519Agreement agreement = new org.bouncycastle.crypto.agreement.X25519Agreement();

        // Extract private key bits - this is the tricky part in JCA
        // For simplicity, let's just use the SPKI header trick in reverse or find the
        // BC private key
        byte[] privEncoded = privateKey.getEncoded(); // PKCS#8
        org.bouncycastle.crypto.params.AsymmetricKeyParameter privParams = org.bouncycastle.crypto.util.PrivateKeyFactory
                .createKey(privEncoded);

        agreement.init(privParams);
        byte[] secret = new byte[agreement.getAgreementSize()];
        agreement.calculateAgreement(pubKeyParams, secret, 0);
        return secret;
    }

    public byte[] deriveKey(byte[] ikm, byte[] salt, String info) {
        HKDFBytesGenerator hkdf = new HKDFBytesGenerator(new SHA256Digest());
        hkdf.init(new HKDFParameters(ikm, salt, info.getBytes()));
        byte[] okm = new byte[32]; // AES-256
        hkdf.generateBytes(okm, 0, okm.length);
        return okm;
    }

    public byte[] encryptAESGCM(byte[] plaintext, byte[] key) throws Exception {
        byte[] iv = new byte[IV_LENGTH_BYTE];
        SecureRandom random = new SecureRandom();
        random.nextBytes(iv);

        Cipher cipher = Cipher.getInstance(AES_ALGO, "BC");
        SecretKeySpec keySpec = new SecretKeySpec(key, "AES");
        GCMParameterSpec gcmSpec = new GCMParameterSpec(TAG_LENGTH_BIT, iv);
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec);

        byte[] ciphertext = cipher.doFinal(plaintext);
        byte[] result = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, result, 0, iv.length);
        System.arraycopy(ciphertext, 0, result, iv.length, ciphertext.length);

        return result;
    }

    public byte[] decryptAESGCM(byte[] encryptedData, byte[] key) throws Exception {
        if (encryptedData.length < IV_LENGTH_BYTE) {
            throw new IllegalArgumentException("Invalid encrypted data length");
        }

        byte[] iv = new byte[IV_LENGTH_BYTE];
        System.arraycopy(encryptedData, 0, iv, 0, IV_LENGTH_BYTE);

        byte[] ciphertext = new byte[encryptedData.length - IV_LENGTH_BYTE];
        System.arraycopy(encryptedData, IV_LENGTH_BYTE, ciphertext, 0, ciphertext.length);

        Cipher cipher = Cipher.getInstance(AES_ALGO, "BC");
        SecretKeySpec keySpec = new SecretKeySpec(key, "AES");
        GCMParameterSpec gcmSpec = new GCMParameterSpec(TAG_LENGTH_BIT, iv);
        cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec);

        return cipher.doFinal(ciphertext);
    }

    public KeyPair generateEd25519KeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("Ed25519", "BC");
        return kpg.generateKeyPair();
    }

    public KeyPair generateX25519KeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("X25519", "BC");
        return kpg.generateKeyPair();
    }

    public byte[] getRawPublicKeyBytes(PublicKey publicKey) throws Exception {
        var params = PublicKeyFactory.createKey(publicKey.getEncoded());
        if (params instanceof Ed25519PublicKeyParameters) {
            return ((Ed25519PublicKeyParameters) params).getEncoded();
        } else if (params instanceof X25519PublicKeyParameters) {
            return ((X25519PublicKeyParameters) params).getEncoded();
        }
        throw new IllegalArgumentException("Unsupported public key type: " + params.getClass().getName());
    }
}
