package com.zerotrust.server.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.connector.Connector;
import org.apache.coyote.http11.Http11NioProtocol;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * TLS Configuration for dual endpoints.
 * 
 * This configuration creates two separate TLS endpoints:
 * - Port 8443: TLS 1.2 for normal/low sensitivity data
 * - Port 9443: TLS 1.3 for sensitive data
 * 
 * IMPORTANT: TLS version is fixed per port and cannot be changed at runtime.
 * This is a zero-trust design principle - the server declares its capabilities
 * but does not dynamically adjust security policies.
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class TlsConfig implements WebServerFactoryCustomizer<TomcatServletWebServerFactory> {

    private final TlsProperties tlsProperties;
    private final ResourceLoader resourceLoader;

    @org.springframework.beans.factory.annotation.Value("${server.port:8080}")
    private int serverPort;

    @Override
    public void customize(TomcatServletWebServerFactory factory) {
        log.info("Configuring TLS endpoints...");

        // Add additional connectors for each TLS endpoint
        for (TlsProperties.TlsEndpoint endpoint : tlsProperties.getEndpoints()) {
            // Skip the port that is already managed by the primary Spring Boot container
            if (endpoint.getPort() == serverPort) {
                log.info("Skipping port {} - handled by primary container (server.port)", endpoint.getPort());
                continue;
            }

            Connector connector = createTlsConnector(endpoint);
            factory.addAdditionalTomcatConnectors(connector);
            log.info("Added TLS {} connector on port {}", endpoint.getVersion(), endpoint.getPort());
        }
    }

    /**
     * Creates a TLS connector for the specified endpoint configuration.
     */
    private Connector createTlsConnector(TlsProperties.TlsEndpoint endpoint) {
        Connector connector = new Connector(TomcatServletWebServerFactory.DEFAULT_PROTOCOL);
        connector.setScheme("https");
        connector.setSecure(true);
        connector.setPort(endpoint.getPort());

        Http11NioProtocol protocol = (Http11NioProtocol) connector.getProtocolHandler();

        try {
            // SSL/TLS Configuration
            protocol.setSSLEnabled(true);

            // In Tomcat 10 (Spring Boot 3.x), we use SSLHostConfig for modern TLS
            // configuration
            org.apache.tomcat.util.net.SSLHostConfig sslHostConfig = new org.apache.tomcat.util.net.SSLHostConfig();
            sslHostConfig.setProtocols(endpoint.getVersion());

            // Cipher suite configuration
            if (endpoint.getCiphers() != null && !endpoint.getCiphers().isEmpty()) {
                sslHostConfig.setCiphers(String.join(",", endpoint.getCiphers()));
            }

            // Keystore configuration
            org.apache.tomcat.util.net.SSLHostConfigCertificate certificate = new org.apache.tomcat.util.net.SSLHostConfigCertificate(
                    sslHostConfig, org.apache.tomcat.util.net.SSLHostConfigCertificate.Type.UNDEFINED);

            String keystorePath = resolveKeystorePath(endpoint.getKeystore());
            certificate.setCertificateKeystoreFile(keystorePath);
            certificate.setCertificateKeystorePassword(endpoint.getKeystorePassword());
            certificate.setCertificateKeyAlias(endpoint.getKeyAlias());
            certificate.setCertificateKeystoreType("JKS");

            sslHostConfig.addCertificate(certificate);
            connector.addSslHostConfig(sslHostConfig);

            log.info("Configured TLS connector: port={}, version={}, ciphers={}",
                    endpoint.getPort(), endpoint.getVersion(), endpoint.getCiphers().size());

        } catch (Exception e) {
            log.error("Failed to configure TLS connector for port {}: {}", endpoint.getPort(), e.getMessage());
            throw new RuntimeException("TLS configuration failed", e);
        }

        return connector;
    }

    /**
     * Resolves the keystore path from classpath or file system.
     */
    private String resolveKeystorePath(String keystorePath) throws IOException {
        if (keystorePath.startsWith("classpath:")) {
            String resourcePath = keystorePath.substring("classpath:".length());
            try (InputStream is = resourceLoader.getResource(keystorePath).getInputStream()) {
                Path tempFile = Files.createTempFile("keystore-", ".jks");
                Files.copy(is, tempFile, StandardCopyOption.REPLACE_EXISTING);
                String absolutePath = tempFile.toAbsolutePath().toString();
                log.info("Extracted classpath keystore {} to {}", keystorePath, absolutePath);
                return absolutePath;
            }
        }
        return keystorePath;
    }

    /**
     * Bean to expose TLS endpoint information for Vault registration.
     */
    @Bean
    public TlsEndpointInfo tlsEndpointInfo() {
        return new TlsEndpointInfo(tlsProperties);
    }

    /**
     * Helper class to provide TLS endpoint information to other services.
     */
    @RequiredArgsConstructor
    public static class TlsEndpointInfo {
        private final TlsProperties tlsProperties;

        public TlsProperties.TlsEndpoint getEndpointByPort(int port) {
            return tlsProperties.getEndpoints().stream()
                    .filter(e -> e.getPort() == port)
                    .findFirst()
                    .orElse(null);
        }

        public TlsProperties getTlsProperties() {
            return tlsProperties;
        }
    }
}
