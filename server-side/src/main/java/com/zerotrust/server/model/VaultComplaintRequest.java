package com.zerotrust.server.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Complaint request from Vault when a client requests a security policy
 * that the server does not satisfy.
 * 
 * The server logs these complaints but does NOT automatically reconfigure.
 * Moderators can review and manually adjust if needed.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VaultComplaintRequest {

    /**
     * Client ID that triggered the complaint.
     */
    @JsonProperty("client_id")
    private String clientId;

    /**
     * TLS version requested by the client.
     */
    @JsonProperty("requested_tls_version")
    private String requestedTlsVersion;

    /**
     * Cipher suites requested by the client.
     */
    @JsonProperty("requested_ciphers")
    private List<String> requestedCiphers;

    /**
     * Reason for the complaint.
     */
    private String reason;

    /**
     * Timestamp of the complaint.
     */
    private LocalDateTime timestamp;

    /**
     * Additional notes or context.
     */
    private String notes;
}
