package com.vbsc.vault.controller;

import com.vbsc.vault.repository.MerkleRootRepository;
import com.vbsc.vault.security.MerkleTreeService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AuditController: Exposes transparency log audit endpoints.
 */
@RestController
@RequestMapping("/audit")
@RequiredArgsConstructor
public class AuditController {

    private final MerkleTreeService merkleTreeService;

    /**
     * Returns an inclusion proof for a specific log entry.
     * Clients can use this to verify that a log entry exists in a Merkle root.
     */
    @GetMapping("/inclusion/{logId}")
    public ResponseEntity<?> getInclusionProof(@PathVariable long logId) {
        try {
            return ResponseEntity.ok(merkleTreeService.generateInclusionProof(logId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "Internal server error"));
        }
    }

    /**
     * Returns the latest signed Merkle root.
     * This provides the most recent checkpoint of the transparency log.
     */
    @GetMapping("/latest-root")
    public ResponseEntity<Map<String, Object>> getLatestRoot() {
        try {
            MerkleRootRepository.MerkleRoot root = merkleTreeService.getLatestMerkleRoot();

            if (root == null) {
                return ResponseEntity.notFound().build();
            }

            Map<String, Object> response = new HashMap<>();
            response.put("id", root.id());
            response.put("rootHash", Base64.getEncoder().encodeToString(root.rootHash()));
            response.put("lastLogId", root.lastLogId());
            response.put("treeSize", root.treeSize());
            response.put("signature", Base64.getEncoder().encodeToString(root.signature()));
            response.put("timestamp", root.timestamp());

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "Internal server error"));
        }
    }

    /**
     * Returns all signed Merkle roots.
     */
    @GetMapping("/roots")
    public ResponseEntity<Map<String, Object>> getAllRoots() {
        try {
            List<MerkleRootRepository.MerkleRoot> roots = merkleTreeService.getAllMerkleRoots();

            List<Map<String, Object>> rootsList = roots.stream().map(root -> {
                Map<String, Object> rootMap = new HashMap<>();
                rootMap.put("id", root.id());
                rootMap.put("rootHash", Base64.getEncoder().encodeToString(root.rootHash()));
                rootMap.put("lastLogId", root.lastLogId());
                rootMap.put("treeSize", root.treeSize());
                rootMap.put("signature", Base64.getEncoder().encodeToString(root.signature()));
                rootMap.put("timestamp", root.timestamp());
                return rootMap;
            }).collect(Collectors.toList());

            return ResponseEntity.ok(Map.of("roots", rootsList, "count", rootsList.size()));

        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "Internal server error"));
        }
    }

    /**
     * Returns an overview of the Merkle tree status.
     */
    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> getTreeOverview() {
        try {
            MerkleRootRepository.MerkleRoot latest = merkleTreeService.getLatestMerkleRoot();
            Map<String, Object> response = new HashMap<>();
            long totalEntries = (latest == null) ? 0 : latest.treeSize();
            response.put("totalEntries", totalEntries);
            response.put("treeDepth", (int) Math.ceil(Math.log(Math.max(1, totalEntries)) / Math.log(2)));
            response.put("latestRootHash",
                    latest != null ? Base64.getEncoder().encodeToString(latest.rootHash()) : null);
            response.put("lastUpdate", latest != null ? latest.timestamp() : null);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "Failed to fetch tree overview"));
        }
    }

    /**
     * Generates a consistency proof between two roots.
     */
    @GetMapping("/consistency/{oldRootId}/{newRootId}")
    public ResponseEntity<?> getConsistencyProof(
            @PathVariable long oldRootId, @PathVariable long newRootId) {
        return ResponseEntity.ok(merkleTreeService.generateConsistencyProof(oldRootId, newRootId));
    }
}
