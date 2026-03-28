package com.vbsc.vault.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Service
@RequiredArgsConstructor
@Slf4j
public class SystemHealthService {

    private final JdbcTemplate jdbcTemplate;
    private final KeyMaster keyMaster;
    private final IntegrityMonitor integrityMonitor;

    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong errorCount = new AtomicLong(0);

    public void recordRequest(boolean success, long latencyMs) {
        totalRequests.incrementAndGet();
        if (!success)
            errorCount.incrementAndGet();
        // In a real app, use a proper metrics library like Micrometer
    }

    public Map<String, Object> getFullHealth() {
        Map<String, Object> health = new HashMap<>();

        // 1. Liveness & Integrity
        boolean safe = !integrityMonitor.isIntegrityViolationDetected();
        health.put("status", safe ? "SECURE" : "CRITICAL_VIOLATION");
        health.put("deadManSwitchActivated", !safe);

        RuntimeMXBean rb = ManagementFactory.getRuntimeMXBean();
        health.put("uptime", Duration.ofMillis(rb.getUptime()).toString());
        health.put("startTime", rb.getStartTime());

        // 2. Dependency Health
        health.put("dependencies", getDependencyHealth());

        // 3. Cryptographic Status
        health.put("crypto", getCryptoStatus());

        // 4. Performance Snapshot
        health.put("performance", getPerformanceSnapshot());

        return health;
    }

    private Map<String, Object> getDependencyHealth() {
        Map<String, Object> deps = new HashMap<>();

        // MySQL
        try {
            jdbcTemplate.execute("SELECT 1");
            deps.put("mysql", "HEALTHY");
        } catch (Exception e) {
            deps.put("mysql", "UNHEALTHY: " + e.getMessage());
        }

        // Disk
        File root = new File("/");
        deps.put("diskFreePercent", (double) root.getFreeSpace() / root.getTotalSpace() * 100);
        deps.put("diskTotalGB", root.getTotalSpace() / (1024 * 1024 * 1024));

        // Entropy (Estimated)
        deps.put("entropyAvailable", true); // SecureRandom is seeded

        // Clock Drift (In a real app, compare with NTP)
        deps.put("clockDriftMs", 0);

        return deps;
    }

    private Map<String, Object> getCryptoStatus() {
        Map<String, Object> crypto = new HashMap<>();
        crypto.put("signingAlgorithm", "Ed25519");
        crypto.put("encryptionAlgorithm", "X25519 / AES-256-GCM");
        crypto.put("fipsCompliance", false); // Default for pure BC

        // Active Key Fingerprints (Safe to show)
        try {
            byte[] pub = keyMaster.getVaultSigningPublicKey();
            crypto.put("signingKeyFingerprint",
                    bytesToHex(java.security.MessageDigest.getInstance("SHA-256").digest(pub)));
        } catch (Exception e) {
            crypto.put("signingKeyFingerprint", "UNKNOWN");
        }

        return crypto;
    }

    private Map<String, Object> getPerformanceSnapshot() {
        Map<String, Object> perf = new HashMap<>();
        perf.put("totalRequests", totalRequests.get());
        perf.put("errorCount", errorCount.get());
        perf.put("errorRate", totalRequests.get() == 0 ? 0 : (double) errorCount.get() / totalRequests.get());
        return perf;
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
