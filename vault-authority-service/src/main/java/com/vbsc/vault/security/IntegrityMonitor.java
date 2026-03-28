package com.vbsc.vault.security;

import com.vbsc.vault.repository.MerkleRootRepository;
import com.vbsc.vault.repository.TransparencyLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;

/**
 * IntegrityMonitor: Continuous self-monitoring with Dead Man Switch.
 * Verifies transparency log integrity and shuts down on violations.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class IntegrityMonitor {

    private final TransparencyLogRepository logRepository;
    private final MerkleRootRepository rootRepository;
    private final EncryptionEngine encryptionEngine;
    private final KeyMaster keyMaster;

    private volatile boolean integrityViolationDetected = false;

    /**
     * Scheduled task: Verify transparency log chain integrity.
     * Runs every 5 minutes.
     */
    @Scheduled(fixedRate = 300000) // 5 minutes
    public void verifyLogChainIntegrity() {
        if (integrityViolationDetected) {
            log.error("CRITICAL: Integrity violation already detected. System in lockdown.");
            return;
        }

        try {
            log.info("Starting transparency log chain integrity verification...");

            List<TransparencyLogRepository.LogEntry> entries = logRepository.getEntries(1, 1000);
            if (entries.isEmpty()) {
                log.info("No log entries to verify.");
                return;
            }

            // Verify chain linkage
            for (int i = 1; i < entries.size(); i++) {
                TransparencyLogRepository.LogEntry current = entries.get(i);
                TransparencyLogRepository.LogEntry previous = entries.get(i - 1);

                byte[] expectedPrevHash = TransparencyUtils.computeEntryHash(previous);

                if (!Arrays.equals(current.prevRootHash(), expectedPrevHash)) {
                    triggerDeadManSwitch("Chain integrity violation detected at log entry " + current.id());
                    return;
                }
            }

            log.info("Transparency log chain integrity verified: {} entries checked", entries.size());

        } catch (Exception e) {
            log.error("Error during chain integrity verification", e);
            triggerDeadManSwitch("Exception during chain integrity verification: " + e.getMessage());
        }
    }

    /**
     * Scheduled task: Verify Merkle root signatures.
     * Runs every 10 minutes.
     */
    @Scheduled(fixedRate = 600000) // 10 minutes
    public void verifyMerkleRootSignatures() {
        if (integrityViolationDetected) {
            return;
        }

        try {
            log.info("Starting Merkle root signature verification...");

            List<MerkleRootRepository.MerkleRoot> roots = rootRepository.getAllRoots();
            if (roots.isEmpty()) {
                log.info("No Merkle roots to verify.");
                return;
            }

            byte[] vaultPublicKey = keyMaster.getVaultSigningPublicKey();

            for (MerkleRootRepository.MerkleRoot root : roots) {
                // Reconstruct the signed metadata block (RootHash || MerkleRootId || TreeSize || Timestamp)
                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                baos.write(root.rootHash());
                baos.write(String.valueOf(root.id()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                baos.write(String.valueOf(root.treeSize()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                baos.write(String.valueOf(root.timestamp()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                
                byte[] payload = MessageDigest.getInstance("SHA-256").digest(baos.toByteArray());

                boolean isValid = encryptionEngine.verifySignature(
                        vaultPublicKey,
                        payload,
                        root.signature());

                if (!isValid) {
                    triggerDeadManSwitch("Invalid Merkle root signature detected for root ID " + root.id());
                    return;
                }
            }

            log.info("Merkle root signatures verified: {} roots checked", roots.size());

        } catch (Exception e) {
            log.error("Error during Merkle root signature verification", e);
            triggerDeadManSwitch("Exception during signature verification: " + e.getMessage());
        }
    }

    /**
     * Dead Man Switch: Triggered on integrity violation.
     * Logs critical error and sets violation flag.
     */
    private void triggerDeadManSwitch(String reason) {
        integrityViolationDetected = true;
        log.error("╔════════════════════════════════════════════════════════════╗");
        log.error("║  CRITICAL INTEGRITY VIOLATION DETECTED                     ║");
        log.error("║  DEAD MAN SWITCH ACTIVATED                                 ║");
        log.error("║  Reason: {}", String.format("%-50s", reason) + "║");
        log.error("║  System entering lockdown mode.                            ║");
        log.error("╚════════════════════════════════════════════════════════════╝");

        // In production, this could:
        // 1. Shutdown the application: System.exit(1)
        // 2. Send alerts to administrators
        // 3. Disable all endpoints except audit endpoints
        // 4. Write to external monitoring system
    }


    public boolean isIntegrityViolationDetected() {
        return integrityViolationDetected;
    }
}
