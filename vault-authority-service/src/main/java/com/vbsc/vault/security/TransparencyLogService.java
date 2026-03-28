package com.vbsc.vault.security;

import com.vbsc.vault.repository.TransparencyLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * TransparencyLogService: Implements cryptographic chaining for append-only
 * logic.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TransparencyLogService {

    private final TransparencyLogRepository repository;
    private final MerkleTreeService merkleTreeService;
    private final KeyMaster keyMaster;

    /**
     * Specialized logging for attestations with Merkle integrity.
     */
    @Transactional
    public void logAttestation(byte[] attestationHash, byte[] clientPubKeyHash, 
                               byte[] domainHash, String metadata) {
        try {
            long timestamp = System.currentTimeMillis();
            String eventType = "ATTESTATION_ISSUED";

            // 1. Get previous entry hash for chaining
            TransparencyLogRepository.LogEntry previous = repository.getLatestEntry();
            byte[] prevEntryHash = (previous == null) ? new byte[32] : TransparencyUtils.computeEntryHash(previous);

            // 2. Sign individual entry for backward compatibility/redundancy
            byte[] signature = keyMaster.sign(attestationHash);

            // 3. Append to database log (returns ID)
            byte[] dummyLeafHash = new byte[32];
            repository.append(eventType, attestationHash, dummyLeafHash, prevEntryHash, signature, metadata, timestamp);
            
            TransparencyLogRepository.LogEntry latest = repository.getLatestEntry();
            if (latest == null) throw new RuntimeException("Logged entry not found");

            // 4. Update Merkle Tree synchronously and get the computed leaf hash
            byte[] leafHash = merkleTreeService.appendLeaf(
                latest.id(),
                eventType,
                attestationHash,
                clientPubKeyHash,
                domainHash,
                timestamp
            );

            // 5. Update the log entry with the computed leaf hash
            repository.updateLeafHash(latest.id(), leafHash);

            log.info("🛡️ Cryptographic transparency maintained for attestation #{}", latest.id());

        } catch (Exception e) {
            log.error("Failed to commit attestation to transparency log", e);
            throw new RuntimeException("Transparency Log Failure", e);
        }
    }

    /**
     * Generic logging for other system events.
     */
    @Transactional
    public void logEvent(String eventType, byte[] dataHash, String metadata) {
        try {
            long timestamp = System.currentTimeMillis();

            // 1. Get previous entry hash for chaining
            TransparencyLogRepository.LogEntry previous = repository.getLatestEntry();
            byte[] prevEntryHash = (previous == null) ? new byte[32] : TransparencyUtils.computeEntryHash(previous);

            // 2. Sign
            byte[] signature = keyMaster.sign(dataHash);
            byte[] dummyLeafHash = new byte[32];
            repository.append(eventType, dataHash, dummyLeafHash, prevEntryHash, signature, metadata, timestamp);
            
            TransparencyLogRepository.LogEntry latest = repository.getLatestEntry();
            if (latest == null) throw new RuntimeException("Logged entry not found");

            // 3. Update Merkle Tree synchronously and get the computed leaf hash
            byte[] leafHash = merkleTreeService.appendLeaf(
                latest.id(),
                eventType,
                dataHash,
                new byte[32], // Dummy clientPubKeyHash
                new byte[32], // Dummy domainHash
                timestamp
            );

            // 4. Update the log entry with the computed leaf hash
            repository.updateLeafHash(latest.id(), leafHash);

            log.info("🛡️ Cryptographic transparency maintained for {} #{}", eventType, latest.id());

        } catch (Exception e) {
            log.error("Failed to append generic event to transparency log", e);
            throw new RuntimeException("Transparency Log Failure", e);
        }
    }


    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
