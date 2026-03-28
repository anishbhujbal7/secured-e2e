package com.zerotrust.server.util;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.ResourceLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.math.BigInteger;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Calendar;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for SecurityUtils - Phase 5
 */
class SecurityUtilsTest {

    @TempDir
    File tempDir;

    @Test
    void testCalculateSpkiPin() throws Exception {
        // Create a test keystore
        KeyStore keyStore = KeyStore.getInstance("JKS");
        keyStore.load(null, null);

        // Generate a test key pair
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        var keyPair = keyGen.generateKeyPair();

        // Create a self-signed certificate
        X509Certificate cert = createSelfSignedCertificate(keyPair);

        keyStore.setKeyEntry("test-alias", keyPair.getPrivate(),
                "password".toCharArray(), new Certificate[] { cert });

        // Save keystore to temp file
        File keystoreFile = new File(tempDir, "test.jks");
        try (FileOutputStream fos = new FileOutputStream(keystoreFile)) {
            keyStore.store(fos, "password".toCharArray());
        }

        // Test SPKI pin calculation
        ResourceLoader resourceLoader = new DefaultResourceLoader();
        String spkiPin = SecurityUtils.calculateSpkiPin(
                resourceLoader,
                "file:" + keystoreFile.getAbsolutePath(),
                "password",
                "test-alias");

        assertNotNull(spkiPin);
        assertTrue(spkiPin.startsWith("sha256/"));
        assertTrue(spkiPin.length() > 10);
    }

    @Test
    void testValidateKeystore() throws Exception {
        // Create a test keystore
        KeyStore keyStore = KeyStore.getInstance("JKS");
        keyStore.load(null, null);

        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        var keyPair = keyGen.generateKeyPair();
        X509Certificate cert = createSelfSignedCertificate(keyPair);

        keyStore.setKeyEntry("test-alias", keyPair.getPrivate(),
                "password".toCharArray(), new Certificate[] { cert });

        File keystoreFile = new File(tempDir, "test.jks");
        try (FileOutputStream fos = new FileOutputStream(keystoreFile)) {
            keyStore.store(fos, "password".toCharArray());
        }

        ResourceLoader resourceLoader = new DefaultResourceLoader();

        // Test valid keystore
        boolean valid = SecurityUtils.validateKeystore(
                resourceLoader,
                "file:" + keystoreFile.getAbsolutePath(),
                "password",
                "test-alias");
        assertTrue(valid);

        // Test invalid alias
        boolean invalid = SecurityUtils.validateKeystore(
                resourceLoader,
                "file:" + keystoreFile.getAbsolutePath(),
                "password",
                "non-existent-alias");
        assertFalse(invalid);
    }

    private X509Certificate createSelfSignedCertificate(java.security.KeyPair keyPair) throws Exception {
        long now = System.currentTimeMillis();
        Date startDate = new Date(now);

        X500Name dnName = new X500Name("CN=Test");
        BigInteger certSerialNumber = new BigInteger(Long.toString(now)); // serial number
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(startDate);
        calendar.add(Calendar.YEAR, 1);
        Date endDate = calendar.getTime();

        ContentSigner contentSigner = new JcaContentSignerBuilder("SHA256WithRSA").build(keyPair.getPrivate());
        JcaX509v3CertificateBuilder certBuilder = new JcaX509v3CertificateBuilder(
                dnName, certSerialNumber, startDate, endDate, dnName, keyPair.getPublic());

        return new JcaX509CertificateConverter().getCertificate(certBuilder.build(contentSigner));
    }
}
