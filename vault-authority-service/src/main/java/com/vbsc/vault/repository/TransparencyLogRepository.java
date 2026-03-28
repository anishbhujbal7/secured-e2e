package com.vbsc.vault.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class TransparencyLogRepository {
    private final JdbcTemplate jdbcTemplate;

    public void append(String eventType, byte[] dataHash, byte[] leafHash, byte[] prevRootHash, byte[] signature, String metadata,
            long timestamp) {
        String sql = "INSERT INTO transparency_log (event_type, data_hash, leaf_hash, prev_root_hash, signature, metadata, timestamp) VALUES (?, ?, ?, ?, ?, ?, ?)";
        jdbcTemplate.update(sql, eventType, dataHash, leafHash, prevRootHash, signature, metadata, timestamp);
    }

    public void updateLeafHash(long id, byte[] leafHash) {
        String sql = "UPDATE transparency_log SET leaf_hash = ? WHERE id = ?";
        jdbcTemplate.update(sql, leafHash, id);
    }

    public List<LogEntry> getEntries(long startId, int limit) {
        String sql = "SELECT * FROM transparency_log WHERE id >= ? ORDER BY id ASC LIMIT ?";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new LogEntry(
                rs.getLong("id"),
                rs.getString("event_type"),
                rs.getBytes("data_hash"),
                rs.getBytes("leaf_hash"),
                rs.getBytes("prev_root_hash"),
                rs.getBytes("signature"),
                rs.getString("metadata"),
                rs.getLong("timestamp")), startId, limit);
    }

    public LogEntry getLatestEntry() {
        String sql = "SELECT * FROM transparency_log ORDER BY id DESC LIMIT 1";
        List<LogEntry> results = jdbcTemplate.query(sql, (rs, rowNum) -> new LogEntry(
                rs.getLong("id"),
                rs.getString("event_type"),
                rs.getBytes("data_hash"),
                rs.getBytes("leaf_hash"),
                rs.getBytes("prev_root_hash"),
                rs.getBytes("signature"),
                rs.getString("metadata"),
                rs.getLong("timestamp")));
        return results.isEmpty() ? null : results.get(0);
    }

    public record LogEntry(Long id, String eventType, byte[] dataHash, byte[] leafHash, byte[] prevRootHash, byte[] signature,
            String metadata, long timestamp) {
    }
}
