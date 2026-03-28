package com.zerotrust.server.controller;

import com.zerotrust.server.model.vault.VaultRegistrationCompleteRequest;
import com.zerotrust.server.model.vault.VaultRegistrationInitiateRequest;
import com.zerotrust.server.model.vault.VaultRegistrationInitiateResponse;
import com.zerotrust.server.service.MockVaultAuthority;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/server/register")
@RequiredArgsConstructor
public class VaultServerRegistrationController {

    private final MockVaultAuthority vaultAuthority;

    @PostMapping("/initiate")
    public ResponseEntity<VaultRegistrationInitiateResponse> initiateRegistration(
            @RequestBody VaultRegistrationInitiateRequest request) {

        log.info("Received registration initiation request for domain: {}", request.getDomain());

        String bindingHash = vaultAuthority.calculateBindingHash(request);
        String nonce = vaultAuthority.generateNonce(request.getDomain(), bindingHash);

        VaultRegistrationInitiateResponse response = VaultRegistrationInitiateResponse.builder()
                .nonce(nonce)
                .vaultIdentity(vaultAuthority.getVaultIdentity())
                .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/complete")
    public ResponseEntity<String> completeRegistration(
            @RequestBody VaultRegistrationCompleteRequest request) {

        log.info("Received registration completion request for domain: {}", request.getDomain());

        boolean success = vaultAuthority.verifyRegistration(
                request.getNonce(),
                request.getSignature(),
                request);

        if (success) {
            log.info("Registration completed successfully for domain: {}", request.getDomain());
            return ResponseEntity.ok("Registration successful");
        } else {
            log.error("Registration failed for domain: {}", request.getDomain());
            return ResponseEntity.status(400).body("Registration failed: Invalid signature or nonce");
        }
    }
}
