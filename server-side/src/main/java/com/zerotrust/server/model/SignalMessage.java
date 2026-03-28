package com.zerotrust.server.model;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import lombok.Data;

/**
 * Base class for all WebSocket messages.
 * 
 * Uses Jackson polymorphic deserialization to handle different message types.
 */
@Data
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = AuthMessage.class, name = "AUTH"),
        @JsonSubTypes.Type(value = ChatMessage.class, name = "MESSAGE"),
        @JsonSubTypes.Type(value = AckMessage.class, name = "ACK")
})
public abstract class SignalMessage {
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String type;
}
