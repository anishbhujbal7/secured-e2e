package com.zerotrust.server.model.vault;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class VaultRegistrationCompleteRequest extends VaultRegistrationInitiateRequest {
    private String nonce;
    private String signature;
}
