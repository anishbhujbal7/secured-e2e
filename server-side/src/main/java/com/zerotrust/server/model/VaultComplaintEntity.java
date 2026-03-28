package com.zerotrust.server.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Entity representing a policy complaint from Vault.
 * 
 * When a client requests a security policy that the server does not satisfy,
 * Vault notifies the server via a complaint. The server logs these complaints
 * but does NOT automatically reconfigure TLS settings.
 * 
 * Moderators can review complaints and manually adjust server configuration if
 * needed.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "vault_complaints", indexes = {
        @Index(name = "idx_complaint_timestamp", columnList = "timestamp")
})
public class VaultComplaintEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * The TLS version requested by the client that the server doesn't support
     * on the requested endpoint.
     */
    @Column(length = 20)
    private String requestedTlsVersion;

    /**
     * Comma-separated list of cipher suites requested by the client.
     */
    @Column(columnDefinition = "TEXT")
    private String requestedCiphers;

    /**
     * Timestamp when the complaint was received.
     */
    @Column(nullable = false)
    private LocalDateTime timestamp;

    /**
     * Additional notes or reason for the complaint.
     */
    @Column(columnDefinition = "TEXT")
    private String notes;

    /**
     * Client ID that triggered the complaint (optional).
     */
    @Column(length = 100)
    private String clientId;

    @PrePersist
    protected void onCreate() {
        if (timestamp == null) {
            timestamp = LocalDateTime.now();
        }
    }
}
