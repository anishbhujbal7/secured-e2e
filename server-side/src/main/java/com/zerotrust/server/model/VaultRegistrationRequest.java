package com.zerotrust.server.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Request sent to Vault during server registration.
 * 
 * The server declares its capabilities (TLS endpoints, cipher suites, SPKI
 * pins)
 * but does NOT request trust. Vault decides whether to issue bindings.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VaultRegistrationRequest {

    /**
     * Server domain (e.g., "localhost" for development).
     */
    @JsonProperty("server_domain")
    private String serverDomain;

    /**
     * List of TLS endpoints the server exposes.
     */
    @JsonProperty("tls_endpoints")
    private List<TlsEndpoint> tlsEndpoints;

    /**
     * Represents a single TLS endpoint configuration.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TlsEndpoint {

        /**
         * Port number (e.g., 8443, 9443).
         */
        private int port;

        /**
         * TLS version (e.g., "TLSv1.2", "TLSv1.3").
         */
        @JsonProperty("tls_version")
        private String tlsVersion;

        /**
         * Supported cipher suites for this endpoint.
         */
        @JsonProperty("cipher_suites")
        private List<String> cipherSuites;

        /**
         * SPKI pin for the certificate used by this endpoint.
         * Format: "sha256/base64encodedpin"
         */
        @JsonProperty("spki_pin")
        private String spkiPin;
    }
}
