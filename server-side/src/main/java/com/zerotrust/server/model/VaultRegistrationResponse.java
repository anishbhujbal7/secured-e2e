package com.zerotrust.server.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Response from Vault after successful server registration.
 * 
 * Contains a signed binding that clients can retrieve to verify
 * the server's declared capabilities.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VaultRegistrationResponse {

    /**
     * Unique identifier for this binding.
     */
    @JsonProperty("binding_id")
    private String bindingId;

    /**
     * Signed binding (JWT or JSON structure).
     * This is what clients retrieve from Vault to verify server capabilities.
     */
    @JsonProperty("signed_binding")
    private String signedBinding;

    /**
     * When this binding expires.
     */
    @JsonProperty("expires_at")
    private LocalDateTime expiresAt;

    /**
     * Status of the registration.
     */
    private String status;

    /**
     * Optional message from Vault.
     */
    private String message;
}
