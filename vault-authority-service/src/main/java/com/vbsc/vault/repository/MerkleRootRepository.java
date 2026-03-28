package com.vbsc.vault.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class MerkleRootRepository {

    private final JdbcTemplate jdbcTemplate;

    public void save(byte[] rootHash, long lastLogId, long treeSize, byte[] signature, long timestamp) {
        String sql = "INSERT INTO merkle_roots (root_hash, last_log_id, tree_size, signature, timestamp) VALUES (?, ?, ?, ?, ?)";
        jdbcTemplate.update(sql, rootHash, lastLogId, treeSize, signature, timestamp);
    }

    public MerkleRoot getLatestRoot() {
        String sql = "SELECT * FROM merkle_roots ORDER BY timestamp DESC LIMIT 1";
        List<MerkleRoot> results = jdbcTemplate.query(sql, (rs, rowNum) -> new MerkleRoot(
                rs.getLong("id"),
                rs.getBytes("root_hash"),
                rs.getLong("last_log_id"),
                rs.getLong("tree_size"),
                rs.getBytes("signature"),
                rs.getLong("timestamp")));
        return results.isEmpty() ? null : results.get(0);
    }

    public List<MerkleRoot> getAllRoots() {
        String sql = "SELECT * FROM merkle_roots ORDER BY timestamp DESC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new MerkleRoot(
                rs.getLong("id"),
                rs.getBytes("root_hash"),
                rs.getLong("last_log_id"),
                rs.getLong("tree_size"),
                rs.getBytes("signature"),
                rs.getLong("timestamp")));
    }

    public record MerkleRoot(Long id, byte[] rootHash, long lastLogId, long treeSize, byte[] signature, long timestamp) {
    }
}
