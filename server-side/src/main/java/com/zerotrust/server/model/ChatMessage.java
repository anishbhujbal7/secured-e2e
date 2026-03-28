package com.zerotrust.server.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * Chat message for sending messages between clients.
 * 
 * Format:
 * {
 * "type": "MESSAGE",
 * "from": "userA",
 * "to": "userB",
 * "payload": "encrypted message content"
 * }
 * 
 * Note: The payload is end-to-end encrypted. The server cannot decrypt it
 * and simply relays it to the recipient.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@JsonTypeName("MESSAGE")
public class ChatMessage extends SignalMessage {

    @NotBlank(message = "Sender is required")
    @JsonProperty("from")
    private String from;

    @NotBlank(message = "Receiver is required")
    @JsonProperty("to")
    private String to;

    @JsonProperty("payload")
    private Object payload;

    @JsonProperty("messageId")
    private Long messageId;
}
