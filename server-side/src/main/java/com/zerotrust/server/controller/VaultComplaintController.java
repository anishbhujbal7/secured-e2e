package com.zerotrust.server.controller;

import com.zerotrust.server.model.VaultComplaintRequest;
import com.zerotrust.server.service.VaultComplaintService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST Controller for receiving Vault complaints.
 * 
 * Vault sends complaints to this endpoint when a client requests
 * a security policy that the server does not satisfy.
 */
@Slf4j
@RestController
@RequestMapping("/api/vault")
@RequiredArgsConstructor
public class VaultComplaintController {

    private final VaultComplaintService complaintService;

    /**
     * Endpoint for Vault to send complaints.
     * 
     * POST /api/vault/complaint
     */
    @PostMapping("/complaint")
    public ResponseEntity<Map<String, String>> receiveComplaint(
            @RequestBody VaultComplaintRequest request) {

        log.info("Received complaint from Vault for client: {}", request.getClientId());

        try {
            complaintService.processComplaint(request);

            return ResponseEntity.ok(Map.of(
                    "status", "RECEIVED",
                    "message", "Complaint logged successfully"));

        } catch (Exception e) {
            log.error("Failed to process complaint: {}", e.getMessage(), e);

            return ResponseEntity.internalServerError().body(Map.of(
                    "status", "ERROR",
                    "message", "Failed to process complaint: " + e.getMessage()));
        }
    }
}
