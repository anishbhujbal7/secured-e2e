package com.zerotrust.server.controller;

import com.zerotrust.server.config.TlsConfig.TlsEndpointInfo;
import com.zerotrust.server.service.SessionRegistry;
import com.zerotrust.server.service.VaultRegistrationService;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Health and monitoring endpoints for the server.
 */
@Slf4j
@RestController
@RequestMapping("/api/health")
@RequiredArgsConstructor
public class HealthController {

    private final TlsEndpointInfo tlsEndpointInfo;
    private final SessionRegistry sessionRegistry;
    private final VaultRegistrationService vaultRegistrationService;

    @GetMapping
    public Map<String, Object> getHealth() {
        return Map.of(
                "status", "UP",
                "service", "zero-trust-server",
                "version", "1.0.0",
                "timestamp", Instant.now().toString());
    }

    @GetMapping("/tls")
    public Map<String, Object> getTlsStatus() {
        List<TlsEndpointStatus> endpoints = tlsEndpointInfo.getTlsProperties().getEndpoints().stream()
                .map(e -> TlsEndpointStatus.builder()
                        .port(e.getPort())
                        .version(e.getVersion())
                        .cipherCount(e.getCiphers().size())
                        .build())
                .collect(Collectors.toList());

        return Map.of(
                "endpoints", endpoints,
                "configured", true,
                "timestamp", Instant.now().toString());
    }

    @GetMapping("/sessions")
    public Map<String, Object> getSessionStats() {
        return Map.of(
                "active_sessions", sessionRegistry.getActiveSessionCount(),
                "status", "OPERATIONAL",
                "timestamp", Instant.now().toString());
    }

    @GetMapping("/vault")
    public Map<String, Object> getVaultStatus() {
        return Map.of(
                "registered", vaultRegistrationService.isRegistered(),
                "bindingId",
                vaultRegistrationService.getCurrentBinding() != null
                        ? vaultRegistrationService.getCurrentBinding().getBindingId()
                        : "N/A",
                "expiresAt",
                vaultRegistrationService.getCurrentBinding() != null
                        ? vaultRegistrationService.getCurrentBinding().getExpiresAt()
                        : "N/A");
    }

    @Data
    @Builder
    public static class TlsEndpointStatus {
        private int port;
        private String version;
        private int cipherCount;
    }
}
