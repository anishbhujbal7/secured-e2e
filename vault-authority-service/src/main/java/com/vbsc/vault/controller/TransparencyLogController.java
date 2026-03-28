package com.vbsc.vault.controller;

import com.vbsc.vault.repository.TransparencyLogRepository;
import com.vbsc.vault.security.MerkleTreeService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/transparency")
@RequiredArgsConstructor
public class TransparencyLogController {

    private final TransparencyLogRepository logRepository;
    private final MerkleTreeService merkleTreeService;

    @GetMapping("/logs")
    public ResponseEntity<Map<String, Object>> getLogs(
            @RequestParam(defaultValue = "1") long startId,
            @RequestParam(defaultValue = "100") int limit) {

        try {
            List<TransparencyLogRepository.LogEntry> entries = logRepository.getEntries(startId, limit);

            List<Map<String, Object>> mappedEntries = entries.stream()
                    .map(entry -> {
                        Map<String, Object> eventMap = new HashMap<>();
                        eventMap.put("id", entry.id());
                        eventMap.put("eventType", entry.eventType());
                        eventMap.put("dataHash", Base64.getEncoder().encodeToString(entry.dataHash()));
                        eventMap.put("signature", Base64.getEncoder().encodeToString(entry.signature()));
                        eventMap.put("metadata", entry.metadata());
                        eventMap.put("timestamp", entry.timestamp());
                        return eventMap;
                    })
                    .collect(Collectors.toList());

            Map<String, Object> response = new HashMap<>();
            response.put("logs", mappedEntries);
            response.put("count", mappedEntries.size());

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "Internal server error: " + e.getMessage()));
        }
    }

    @GetMapping("/inclusion")
    public ResponseEntity<?> getInclusionProof(@RequestParam long logEntryId) {
        try {
            return ResponseEntity.ok(merkleTreeService.generateInclusionProof(logEntryId));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/consistency")
    public ResponseEntity<?> getConsistencyProof(@RequestParam long from, @RequestParam long to) {
        return ResponseEntity.ok(merkleTreeService.generateConsistencyProof(from, to));
    }

    @GetMapping("/root/latest")
    public ResponseEntity<?> getLatestRoot() {
        var root = merkleTreeService.getLatestMerkleRoot();
        if (root == null) return ResponseEntity.notFound().build();
        
        Map<String, Object> response = new HashMap<>();
        response.put("merkleRootId", root.id());
        response.put("treeSize", root.treeSize());
        response.put("rootHash", Base64.getEncoder().encodeToString(root.rootHash()));
        response.put("rootSignature", Base64.getEncoder().encodeToString(root.signature()));
        response.put("timestamp", root.timestamp());
        
        return ResponseEntity.ok(response);
    }
}
