package com.vbsc.vault.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class RegistrationAttemptRepository {
    private final JdbcTemplate jdbcTemplate;

    public void logAttempt(String sourceIp, String domain, String errorReason) {
        String sql = "INSERT INTO registration_attempts (source_ip, domain, error_reason, timestamp) VALUES (?, ?, ?, ?)";
        jdbcTemplate.update(sql, sourceIp, domain, errorReason, System.currentTimeMillis());
    }

    public List<RegistrationAttempt> findLatest(int limit) {
        String sql = "SELECT * FROM registration_attempts ORDER BY timestamp DESC LIMIT ?";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new RegistrationAttempt(
                rs.getLong("id"),
                rs.getString("source_ip"),
                rs.getString("domain"),
                rs.getString("error_reason"),
                rs.getLong("timestamp")), limit);
    }

    public record RegistrationAttempt(long id, String sourceIp, String domain, String errorReason, long timestamp) {
    }
}
