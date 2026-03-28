package com.vbsc.vault.security;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * NonceService: Generates and validates single-use, TTL-managed challenge
 * nonces.
 * Hardened to bind nonces to specific subjects (identities) to prevent theft.
 */
@Service
public class NonceService {

    private static final int NONCE_SIZE = 32; // 256 bits
    private static final long NONCE_TTL_MS = TimeUnit.MINUTES.toMillis(15);

    private record NonceData(String subject, String bindingHash, long expiresAt) {
    }

    private final Map<String, NonceData> nonces = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();

    // Telemetry Counters
    private final AtomicLong clientNonceReuseAttempts = new AtomicLong(0);
    private final AtomicLong serverNonceExpirations = new AtomicLong(0);
    private final AtomicLong rejectionCounts = new AtomicLong(0);

    public String generateNonce(String subject, String bindingHash) {
        byte[] nonceBytes = new byte[NONCE_SIZE];
        secureRandom.nextBytes(nonceBytes);
        String nonce = Base64.getEncoder().encodeToString(nonceBytes);
        nonces.put("SERV:" + nonce, new NonceData(subject, bindingHash, System.currentTimeMillis() + NONCE_TTL_MS));
        return nonce;
    }

    public boolean validateAndConsume(String nonce, String subject, String bindingHash) {
        NonceData data = nonces.remove("SERV:" + nonce);
        if (data == null) {
            rejectionCounts.incrementAndGet();
            return false;
        }

        if (!SecureComparison.constantTimeStringEquals(data.subject(), subject)) {
            rejectionCounts.incrementAndGet();
            return false;
        }

        if (data.bindingHash() != null && !SecureComparison.constantTimeStringEquals(data.bindingHash(), bindingHash)) {
            rejectionCounts.incrementAndGet();
            return false;
        }

        boolean valid = System.currentTimeMillis() <= data.expiresAt();
        if (!valid) {
            serverNonceExpirations.incrementAndGet();
            rejectionCounts.incrementAndGet();
        }
        return valid;
    }

    public String generateNonce(String subject) {
        return generateNonce(subject, null);
    }

    public boolean validateAndConsume(String nonce, String subject) {
        return validateAndConsume(nonce, subject, null);
    }

    public boolean recordClientNonce(String clientNonce, String clientSigningPubKey) {
        String key = "CLNT:" + clientSigningPubKey + ":" + clientNonce;

        if (nonces.containsKey(key)) {
            clientNonceReuseAttempts.incrementAndGet();
            return false;
        }

        nonces.put(key, new NonceData(clientSigningPubKey, null, System.currentTimeMillis() + NONCE_TTL_MS));
        return true;
    }

    @Scheduled(fixedRate = 60000)
    public void cleanup() {
        long now = System.currentTimeMillis();
        nonces.entrySet().removeIf(entry -> entry.getValue().expiresAt() < now);
    }

    public Map<String, Long> getNonceStats() {
        Map<String, Long> stats = new HashMap<>();
        stats.put("clientNonceReuseAttempts", clientNonceReuseAttempts.get());
        stats.put("serverNonceExpirations", serverNonceExpirations.get());
        stats.put("rejectionCounts", rejectionCounts.get());
        stats.put("activeNonces", (long) nonces.size());
        return stats;
    }
}
