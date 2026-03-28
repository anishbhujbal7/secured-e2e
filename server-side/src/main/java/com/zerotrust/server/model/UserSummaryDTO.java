package com.zerotrust.server.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSummaryDTO {
    private String username;
    private boolean connected;
    private String signingPublicKey;
    private LocalDateTime lastSeen;
}
