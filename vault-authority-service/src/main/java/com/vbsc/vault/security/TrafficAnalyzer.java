package com.vbsc.vault.security;

import com.vbsc.vault.repository.BlacklistRepository;
import com.vbsc.vault.repository.SecurityEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TrafficAnalyzer {

    private final SecurityEventRepository eventRepository;
    private final BlacklistRepository blacklistRepository;
    private final SecurityLogger securityLogger;

    /**
     * Run every minute to check for anomalies.
     * Heuristic: Block IP if > 5 CRITICAL/HIGH events in last minute.
     */
    @Scheduled(fixedRate = 60000)
    public void analyzeTraffic() {
        long oneMinuteAgo = System.currentTimeMillis() - 60000;

        // Fetch recent events
        List<SecurityEventRepository.SecurityEvent> events = eventRepository.findRecent(1000);

        // Group by IP
        Map<String, Long> failuresPerIp = events.stream()
                .filter(e -> e.timestamp() > oneMinuteAgo)
                .filter(e -> "CRITICAL".equals(e.severity()) || "HIGH".equals(e.severity()))
                .collect(Collectors.groupingBy(SecurityEventRepository.SecurityEvent::sourceIp, Collectors.counting()));

        // Check thresholds
        failuresPerIp.forEach((ip, count) -> {
            if (count >= 5) {
                if (!blacklistRepository.isIpBlocked(ip)) {
                    log.error("Automatic blocking engaged for {}: {} critical failures in 1 min", ip, count);
                    blacklistRepository.blockIp(ip, "HEURISTIC_BLOCK: High Failure Rate (" + count + "/min)");
                    securityLogger.log(ip, "AUTO_BLOCK", "CRITICAL", "Heuristic threshold exceeded");
                }
            }
        });
    }
}
