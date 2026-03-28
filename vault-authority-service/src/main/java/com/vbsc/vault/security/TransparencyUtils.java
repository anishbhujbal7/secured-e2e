package com.vbsc.vault.security;

import com.vbsc.vault.repository.TransparencyLogRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class TransparencyUtils {

    public static byte[] computeEntryHash(TransparencyLogRepository.LogEntry entry) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(entry.eventType().getBytes(StandardCharsets.UTF_8));
            digest.update(entry.dataHash());
            // Handling potentially null prevRootHash if database was migrated
            byte[] prevHash = entry.prevRootHash();
            digest.update(prevHash != null ? prevHash : new byte[32]);
            digest.update(entry.signature());
            return digest.digest();
        } catch (Exception e) {
            throw new RuntimeException("Hashing failed", e);
        }
    }
}
