package com.vbsc.vault.security;

import com.vbsc.vault.repository.SecurityEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class SecurityLogger {
    private final SecurityEventRepository repository;

    @Async
    public void log(String ip, String type, String severity, String details) {
        try {
            repository.logEvent(ip, type, severity, details);
            log.warn("SECURITY EVENT [{}]: {} - {} ({})", severity, type, details, ip);
        } catch (Exception e) {
            log.error("Failed to log security event", e);
        }
    }
}
