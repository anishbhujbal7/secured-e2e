package com.zerotrust.server.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * Authentication message - MUST be the first message sent by a client.
 * 
 * Format:
 * {
 * "type": "AUTH",
 * "clientId": "user123"
 * }
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@JsonTypeName("AUTH")
public class AuthMessage extends SignalMessage {

    @NotBlank(message = "Client ID is required")
    @JsonProperty("clientId")
    private String clientId;

    @NotBlank(message = "Attestation token is required")
    @JsonProperty("attestation")
    private String attestation;

    @JsonProperty("username")
    private String username;  // Optional, defaults to clientId if not provided
}
