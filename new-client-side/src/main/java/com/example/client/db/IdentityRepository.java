package com.example.client.db;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class IdentityRepository {

    private final DatabaseManager dbManager;

    public void saveIdentity(KeyPair signingPair, KeyPair encryptionPair) throws Exception {
        String sql = "INSERT OR REPLACE INTO client_identity (id, signing_priv_key, signing_pub_key, encryption_priv_key, encryption_pub_key) VALUES (1, ?, ?, ?, ?)";
        try (Connection conn = dbManager.getConnection(); PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setBytes(1, signingPair.getPrivate().getEncoded());
            pstmt.setBytes(2, signingPair.getPublic().getEncoded());
            pstmt.setBytes(3, encryptionPair.getPrivate().getEncoded());
            pstmt.setBytes(4, encryptionPair.getPublic().getEncoded());
            pstmt.executeUpdate();
        }
    }

    public Optional<IdentityData> getIdentity() throws Exception {
        String sql = "SELECT signing_priv_key, signing_pub_key, encryption_priv_key, encryption_pub_key FROM client_identity WHERE id = 1";
        try (Connection conn = dbManager.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql);
                ResultSet rs = pstmt.executeQuery()) {
            if (rs.next()) {
                byte[] signingPriv = rs.getBytes("signing_priv_key");
                byte[] signingPub = rs.getBytes("signing_pub_key");
                byte[] encPriv = rs.getBytes("encryption_priv_key");
                byte[] encPub = rs.getBytes("encryption_pub_key");

                KeyFactory edKf = KeyFactory.getInstance("Ed25519", "BC");
                KeyFactory xKf = KeyFactory.getInstance("X25519", "BC");

                PrivateKey sPriv = edKf.generatePrivate(new PKCS8EncodedKeySpec(signingPriv));
                PublicKey sPub = edKf.generatePublic(new X509EncodedKeySpec(signingPub));
                PrivateKey ePriv = xKf.generatePrivate(new PKCS8EncodedKeySpec(encPriv));
                PublicKey ePub = xKf.generatePublic(new X509EncodedKeySpec(encPub));

                return Optional.of(new IdentityData(new KeyPair(sPub, sPriv), new KeyPair(ePub, ePriv)));
            }
        }
        return Optional.empty();
    }

    public record IdentityData(KeyPair signingKeyPair, KeyPair encryptionKeyPair) {
    }
}
