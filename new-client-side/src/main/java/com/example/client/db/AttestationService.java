package com.example.client.db;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AttestationService {

    private final DatabaseManager dbManager;

    public void saveAttestation(String domain, String blob) {
        // Simple simplified version: one binding per domain, expires in 24h
        long expiresAt = System.currentTimeMillis() + (24 * 60 * 60 * 1000);
        String sql = "INSERT INTO attestations (domain, blob, expires_at) VALUES (?, ?, ?) " +
                     "ON CONFLICT(domain) DO UPDATE SET blob=excluded.blob, expires_at=excluded.expires_at";
        
        // Note: SQLite ON CONFLICT requires a unique index on domain.
        // I should update DatabaseManager to add that unique constraint.

        try (Connection conn = dbManager.getConnection(); PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, domain);
            pstmt.setString(2, blob);
            pstmt.setLong(3, expiresAt);
            pstmt.executeUpdate();
            log.info("Cached attestation for domain: {}", domain);
        } catch (Exception e) {
            log.error("Failed to cache attestation for domain: {}", domain, e);
        }
    }

    public Optional<String> getCachedAttestation(String domain) {
        String sql = "SELECT blob FROM attestations WHERE domain = ? AND expires_at > ?";
        try (Connection conn = dbManager.getConnection(); PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, domain);
            pstmt.setLong(2, System.currentTimeMillis());
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(rs.getString("blob"));
                }
            }
        } catch (Exception e) {
            log.warn("Failed to retrieve cached attestation for domain: {}", domain);
        }
        return Optional.empty();
    }
}
