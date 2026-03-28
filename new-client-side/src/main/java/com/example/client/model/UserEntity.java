package com.example.client.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * User entity for authentication
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "users", indexes = {
        @Index(name = "idx_username_domain", columnList = "username, domain", unique = true)
})
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String username;

    @Column(nullable = false, length = 100)
    private String domain;

    @Column(nullable = false, unique = true, length = 100)
    private String identityId;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (identityId == null || identityId.isEmpty()) {
            identityId = generateIdentityId();
        }
    }

    private String generateIdentityId() {
        return "ID-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /**
     * Get full username with domain
     */
    public String getFullUsername() {
        return username + "@" + domain;
    }
}
