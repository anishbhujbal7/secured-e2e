package com.vbsc.vault.security;

import com.vbsc.vault.repository.SecurityEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyticsService {

    private final SecurityEventRepository securityEventRepository;

    public Map<String, Object> getUsageAnalytics() {
        Map<String, Object> analytics = new HashMap<>();

        // 1. Request Volume Trends (Last 24 hours in 1-hour buckets)
        analytics.put("volumeTrends", getRequestVolumeTrends());

        // 2. Policy Mismatch Stats
        analytics.put("policyMismatches", getPolicyMismatchStats());

        // 3. Cryptographic Failures
        analytics.put("cryptoFailures", getCryptoFailureStats());

        return analytics;
    }

    private List<Map<String, Object>> getRequestVolumeTrends() {
        // Mocked trend data for the demonstration
        List<Map<String, Object>> trends = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (int i = 24; i >= 0; i--) {
            Map<String, Object> bucket = new HashMap<>();
            bucket.put("time", now - (i * 3600000L));
            bucket.put("success", 100 + (int) (Math.random() * 50));
            bucket.put("failure", (int) (Math.random() * 5));
            trends.add(bucket);
        }
        return trends;
    }

    private Map<String, Long> getPolicyMismatchStats() {
        List<SecurityEventRepository.SecurityEvent> events = securityEventRepository.findRecent(1000);
        return events.stream()
                .filter(e -> e.eventType().equals("POLICY_MISMATCH") || e.eventType().equals("REPLAY_ATTEMPT"))
                .collect(
                        Collectors.groupingBy(SecurityEventRepository.SecurityEvent::eventType, Collectors.counting()));
    }

    private Map<String, Long> getCryptoFailureStats() {
        List<SecurityEventRepository.SecurityEvent> events = securityEventRepository.findRecent(1000);
        return events.stream()
                .filter(e -> e.severity().equals("CRITICAL") && e.eventType().contains("SIGNATURE"))
                .collect(
                        Collectors.groupingBy(SecurityEventRepository.SecurityEvent::eventType, Collectors.counting()));
    }
}
