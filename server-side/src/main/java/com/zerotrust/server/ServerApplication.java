package com.zerotrust.server;

import com.zerotrust.server.config.TlsConfig.TlsEndpointInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

/**
 * Zero-Trust Communication Server
 * 
 * A secure messaging relay server with Vault-based trust binding.
 */
@Slf4j
@SpringBootApplication
public class ServerApplication {

    @Autowired(required = false)
    private TlsEndpointInfo tlsEndpointInfo;

    public static void main(String[] args) {
        SpringApplication.run(ServerApplication.class, args);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        log.info("=".repeat(80));
        log.info("  ZERO-TRUST COMMUNICATION SERVER - READY");
        log.info("=".repeat(80));

        if (tlsEndpointInfo == null || tlsEndpointInfo.getTlsProperties() == null) {
            log.warn("  TLS configuration not fully initialized - skipping endpoint logging.");
            return;
        }

        log.info("");
        log.info("  TLS Endpoints (Fixed):");

        var endpoints = tlsEndpointInfo.getTlsProperties().getEndpoints();
        if (endpoints != null) {
            for (var endpoint : endpoints) {
                log.info("    - Port {}: {} (Ciphers: {})",
                        endpoint.getPort(),
                        endpoint.getVersion(),
                        endpoint.getCiphers().size());
            }

            log.info("");
            log.info("  WebSocket Endpoints:");
            for (var endpoint : endpoints) {
                log.info("    - wss://localhost:{}/ws", endpoint.getPort());
            }
        }

        log.info("");
        log.info("  Health Check:");
        log.info("    - https://localhost:8443/api/health");
        log.info("");
        log.info("  Security Model:");
        log.info("    - Vault manages trust");
        log.info("    - Clients enforce policies");
        log.info("    - Server relays encrypted data");
        log.info("");
        log.info("=".repeat(80));
    }
}
