package com.vbsc.vault.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ServerBindingRepository {
    private final JdbcTemplate jdbcTemplate;

    public void save(byte[] domainHash, byte[] bindingDataEnc, byte[] serverPublicKeyEnc, byte[] policyEnc,
            long createdAt, long expiresAt) {
        String sql = "INSERT INTO server_bindings (domain_hash, binding_data_enc, server_public_key_enc, policy_enc, status, created_at, expires_at) VALUES (?, ?, ?, ?, 'ACTIVE', ?, ?)";
        jdbcTemplate.update(sql, domainHash, bindingDataEnc, serverPublicKeyEnc, policyEnc, createdAt, expiresAt);
    }

    public void updateStatus(byte[] domainHash, String status) {
        String sql = "UPDATE server_bindings SET status = ? WHERE domain_hash = ?";
        jdbcTemplate.update(sql, status, domainHash);
    }

    public Optional<BindingEntry> findByDomainHash(byte[] domainHash) {
        String sql = "SELECT * FROM server_bindings WHERE domain_hash = ? ORDER BY id DESC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new BindingEntry(
                rs.getLong("id"),
                rs.getBytes("domain_hash"),
                rs.getBytes("binding_data_enc"),
                rs.getBytes("server_public_key_enc"),
                rs.getBytes("policy_enc"),
                rs.getString("status"),
                rs.getLong("created_at"),
                rs.getLong("expires_at")), (Object) domainHash).stream().findFirst();
    }

    public java.util.List<BindingEntry> findAll() {
        String sql = "SELECT * FROM server_bindings ORDER BY created_at DESC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new BindingEntry(
                rs.getLong("id"),
                rs.getBytes("domain_hash"),
                rs.getBytes("binding_data_enc"),
                rs.getBytes("server_public_key_enc"),
                rs.getBytes("policy_enc"),
                rs.getString("status"),
                rs.getLong("created_at"),
                rs.getLong("expires_at")));
    }

    public record BindingEntry(Long id, byte[] domainHash, byte[] bindingDataEnc, byte[] serverPublicKeyEnc,
            byte[] policyEnc, String status, long createdAt, long expiresAt) {
    }
}
