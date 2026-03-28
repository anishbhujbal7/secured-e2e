package com.vbsc.vault.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class SecurityEventRepository {
    private final JdbcTemplate jdbcTemplate;

    public void logEvent(String sourceIp, String eventType, String severity, String details) {
        String sql = "INSERT INTO security_events (source_ip, event_type, severity, details, timestamp) VALUES (?, ?, ?, ?, ?)";
        jdbcTemplate.update(sql, sourceIp, eventType, severity, details, System.currentTimeMillis());
    }

    public List<SecurityEvent> findRecent(int limit) {
        String sql = "SELECT * FROM security_events ORDER BY timestamp DESC LIMIT ?";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new SecurityEvent(
                rs.getLong("id"),
                rs.getString("source_ip"),
                rs.getString("event_type"),
                rs.getString("severity"),
                rs.getString("details"),
                rs.getLong("timestamp")), limit);
    }

    public int countEventsByIp(String ip, long sinceTimestamp) {
        String sql = "SELECT COUNT(*) FROM security_events WHERE source_ip = ? AND timestamp > ?";
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, ip, sinceTimestamp);
        return count != null ? count : 0;
    }

    public record SecurityEvent(long id, String sourceIp, String eventType, String severity, String details,
            long timestamp) {
    }
}
