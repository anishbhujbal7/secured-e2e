package com.zerotrust.server.model.vault;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VaultRegistrationInitiateResponse {
    private String nonce;
    private String vaultIdentity;
}
