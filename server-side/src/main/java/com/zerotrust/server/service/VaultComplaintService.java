package com.zerotrust.server.service;

import com.zerotrust.server.model.VaultComplaintEntity;
import com.zerotrust.server.model.VaultComplaintRequest;
import com.zerotrust.server.repository.VaultComplaintRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Service for handling Vault complaints.
 * 
 * When a client requests a security policy that the server does not satisfy,
 * Vault sends a complaint to the server. This service:
 * 1. Accepts and validates the complaint
 * 2. Persists it to the database
 * 3. Logs warnings for monitoring
 * 
 * IMPORTANT: The server does NOT automatically reconfigure TLS settings.
 * Complaints are logged for manual review by moderators.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VaultComplaintService {

    private final VaultComplaintRepository complaintRepository;
    private final AuditService auditService;

    /**
     * Processes a complaint from Vault.
     */
    @Transactional
    public void processComplaint(VaultComplaintRequest request) {
        log.warn("=".repeat(60));
        log.warn("VAULT COMPLAINT RECEIVED");
        log.warn("=".repeat(60));
        log.warn("Client ID: {}", request.getClientId());
        log.warn("Requested TLS Version: {}", request.getRequestedTlsVersion());
        log.warn("Requested Ciphers: {}", request.getRequestedCiphers());
        log.warn("Reason: {}", request.getReason());
        log.warn("Notes: {}", request.getNotes());
        log.warn("=".repeat(60));

        // Persist complaint to database
        VaultComplaintEntity entity = VaultComplaintEntity.builder()
                .clientId(request.getClientId())
                .requestedTlsVersion(request.getRequestedTlsVersion())
                .requestedCiphers(
                        request.getRequestedCiphers() != null ? String.join(",", request.getRequestedCiphers()) : null)
                .notes(request.getNotes() != null ? request.getNotes() : request.getReason())
                .timestamp(request.getTimestamp() != null ? request.getTimestamp() : LocalDateTime.now())
                .build();

        complaintRepository.save(entity);

        auditService.logVaultComplaint(request.getClientId(), request.getRequestedTlsVersion(), request.getReason());

        log.info("Complaint persisted to database with ID: {}", entity.getId());
        log.warn("ACTION REQUIRED: Review complaint and consider manual TLS configuration adjustment");
    }

    /**
     * Retrieves recent complaints for monitoring.
     */
    public java.util.List<VaultComplaintEntity> getRecentComplaints(int days) {
        LocalDateTime since = LocalDateTime.now().minusDays(days);
        return complaintRepository.findRecentComplaints(since);
    }

    /**
     * Retrieves all complaints.
     */
    public java.util.List<VaultComplaintEntity> getAllComplaints() {
        return complaintRepository.findAllByOrderByTimestampDesc();
    }
}
