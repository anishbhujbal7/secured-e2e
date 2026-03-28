package com.vbsc.vault.controller;

import com.vbsc.vault.repository.TransparencyLogRepository;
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

/**
 * AdminAuditController: Provides endpoints for querying administrative audit
 * logs.
 */
@RestController
@RequestMapping("/admin/audit")
@RequiredArgsConstructor
public class AdminAuditController {

    private final TransparencyLogRepository logRepository;

    /**
     * Query administrative events from the transparency log.
     * Returns events filtered by type prefix "ADMIN_".
     */
    @GetMapping("/events")
    public ResponseEntity<Map<String, Object>> getAdminEvents(
            @RequestParam(defaultValue = "1") long startId,
            @RequestParam(defaultValue = "100") int limit) {

        try {
            List<TransparencyLogRepository.LogEntry> allEntries = logRepository.getEntries(startId, limit);

            // Filter for administrative events
            List<Map<String, Object>> adminEvents = allEntries.stream()
                    .filter(entry -> entry.eventType().startsWith("ADMIN_"))
                    .map(entry -> {
                        Map<String, Object> eventMap = new HashMap<>();
                        eventMap.put("id", entry.id());
                        eventMap.put("eventType", entry.eventType());
                        eventMap.put("dataHash", Base64.getEncoder().encodeToString(entry.dataHash()));
                        eventMap.put("timestamp", entry.timestamp());
                        eventMap.put("signature", Base64.getEncoder().encodeToString(entry.signature()));
                        return eventMap;
                    })
                    .collect(Collectors.toList());

            Map<String, Object> response = new HashMap<>();
            response.put("events", adminEvents);
            response.put("count", adminEvents.size());
            response.put("startId", startId);
            response.put("limit", limit);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "Internal server error"));
        }
    }

    /**
     * Get statistics about administrative events.
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getAdminStats() {
        try {
            List<TransparencyLogRepository.LogEntry> allEntries = logRepository.getEntries(1, 10000);

            Map<String, Long> eventTypeCounts = allEntries.stream()
                    .filter(entry -> entry.eventType().startsWith("ADMIN_"))
                    .collect(Collectors.groupingBy(
                            TransparencyLogRepository.LogEntry::eventType,
                            Collectors.counting()));

            Map<String, Object> response = new HashMap<>();
            response.put("totalAdminEvents", eventTypeCounts.values().stream().mapToLong(Long::longValue).sum());
            response.put("eventTypeCounts", eventTypeCounts);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "Internal server error"));
        }
    }
}
