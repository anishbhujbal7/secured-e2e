package com.zerotrust.server.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Configuration properties for TLS endpoints.
 * Binds to app.tls.endpoints in application.yml
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "app.tls")
public class TlsProperties {
    
    private List<TlsEndpoint> endpoints;
    
    @Data
    public static class TlsEndpoint {
        private int port;
        private String version;
        private String keystore;
        private String keystorePassword;
        private String keyAlias;
        private List<String> ciphers;
    }
}
