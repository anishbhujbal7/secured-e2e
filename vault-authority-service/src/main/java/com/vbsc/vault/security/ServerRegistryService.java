package com.vbsc.vault.security;

import com.vbsc.vault.repository.ServerBindingRepository;
import com.vbsc.vault.repository.TransparencyLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ServerRegistryService {

    private final ServerBindingRepository serverBindingRepository;
    private final EncryptionEngine encryptionEngine;
    private final TransparencyLogRepository logRepository;

    public List<Map<String, Object>> getAllServersDetailed() {
        return serverBindingRepository.findAll().stream()
                .map(this::enrichBinding)
                .collect(Collectors.toList());
    }

    public Optional<Map<String, Object>> getServerDetail(String domainHashBase64) {
        byte[] domainHash = Base64.getDecoder().decode(domainHashBase64);
        return serverBindingRepository.findByDomainHash(domainHash)
                .map(this::enrichBindingDetailed);
    }

    private Map<String, Object> enrichBinding(ServerBindingRepository.BindingEntry b) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", b.id());
        map.put("domainHash", Base64.getEncoder().encodeToString(b.domainHash()));
        map.put("status", b.status());
        map.put("createdAt", b.createdAt());
        map.put("expiresAt", b.expiresAt());
        return map;
    }

    private Map<String, Object> enrichBindingDetailed(ServerBindingRepository.BindingEntry b) {
        Map<String, Object> map = enrichBinding(b);

        try {
            // Decrypt policy metadata
            String policy = encryptionEngine.decryptField(b.policyEnc());
            map.put("policy", policy);

            // Note: In a real app we'd parse the policy JSON to extract TLS/Ciphers
            // For now we'll return the raw string which is likely JSON

            // Fingerprints
            byte[] pubKey = encryptionEngine.decryptBytesField(b.serverPublicKeyEnc());
            map.put("publicKeyFingerprint",
                    bytesToHex(java.security.MessageDigest.getInstance("SHA-256").digest(pubKey)));

            // Lifecycle Timeline
            map.put("timeline", getTimelineFromLogs(b.domainHash(), b.createdAt()));

        } catch (Exception e) {
            log.error("Failed to decrypt server metadata for {}", map.get("domainHash"), e);
            map.put("error", "Metadata decryption failed");
        }

        return map;
    }

    private List<Map<String, Object>> getTimelineFromLogs(byte[] domainHash, long createdAt) {
        List<Map<String, Object>> events = new ArrayList<>();

        // 1. Initial Registration
        events.add(new HashMap<>(Map.of("type", "INITIAL_REGISTRATION", "timestamp", createdAt, "status", "SUCCESS")));

        // 2. Search logs for binding/rotation events
        try {
            List<TransparencyLogRepository.LogEntry> logs = logRepository.getEntries(1, 1000);
            for (TransparencyLogRepository.LogEntry entry : logs) {
                if (entry.eventType().contains("BINDING") || entry.eventType().contains("ROTATION")) {
                    Map<String, Object> logEvent = new HashMap<>();
                    logEvent.put("type", entry.eventType());
                    logEvent.put("timestamp", entry.timestamp());
                    logEvent.put("status", "LOGGED");
                    logEvent.put("logId", entry.id());
                    events.add(logEvent);
                }
            }
        } catch (Exception e) {
            log.error("Failed to fetch timeline logs", e);
        }

        events.sort((e1, e2) -> Long.compare((Long) e1.get("timestamp"), (Long) e2.get("timestamp")));
        return events;
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
