package com.vbsc.vault.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class BlacklistRepository {
    private final JdbcTemplate jdbcTemplate;

    // ---- IP Blacklist ----

    public void blockIp(String ipAddress, String reason) {
        String sql = "INSERT IGNORE INTO ip_blacklist (ip_address, reason, blocked_at) VALUES (?, ?, ?)";
        jdbcTemplate.update(sql, ipAddress, reason, System.currentTimeMillis());
    }

    public boolean isIpBlocked(String ipAddress) {
        String sql = "SELECT COUNT(*) FROM ip_blacklist WHERE ip_address = ?";
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, ipAddress);
        return count != null && count > 0;
    }

    public void unblockIp(String ipAddress) {
        String sql = "DELETE FROM ip_blacklist WHERE ip_address = ?";
        jdbcTemplate.update(sql, ipAddress);
    }

    public List<IpBlacklistEntry> getAllBlockedIps() {
        String sql = "SELECT * FROM ip_blacklist ORDER BY blocked_at DESC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new IpBlacklistEntry(
                rs.getLong("id"),
                rs.getString("ip_address"),
                rs.getString("reason"),
                rs.getLong("blocked_at")));
    }

    // ---- Server Blacklist ----

    public void blockServer(byte[] domainHash, String reason) {
        String sql = "INSERT IGNORE INTO server_blacklist (domain_hash, reason, blocked_at) VALUES (?, ?, ?)";
        jdbcTemplate.update(sql, domainHash, reason, System.currentTimeMillis());
    }

    public boolean isServerBlocked(byte[] domainHash) {
        String sql = "SELECT COUNT(*) FROM server_blacklist WHERE domain_hash = ?";
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, domainHash);
        return count != null && count > 0;
    }

    public void unblockServer(byte[] domainHash) {
        String sql = "DELETE FROM server_blacklist WHERE domain_hash = ?";
        jdbcTemplate.update(sql, domainHash);
    }

    public List<ServerBlacklistEntry> getAllBlockedServers() {
        String sql = "SELECT * FROM server_blacklist ORDER BY blocked_at DESC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new ServerBlacklistEntry(
                rs.getLong("id"),
                rs.getBytes("domain_hash"),
                rs.getString("reason"),
                rs.getLong("blocked_at")));
    }

    public record IpBlacklistEntry(long id, String ipAddress, String reason, long blockedAt) {
    }

    public record ServerBlacklistEntry(long id, byte[] domainHash, String reason, long blockedAt) {
    }
}
