package com.zerotrust.server.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * Acknowledgment message sent by the server.
 * 
 * Format:
 * {
 * "type": "ACK",
 * "status": "SUCCESS",
 * "message": "Authentication successful"
 * }
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@JsonTypeName("ACK")
public class AckMessage extends SignalMessage {

    @JsonProperty("status")
    private String status;

    @JsonProperty("message")
    private String message;
}
