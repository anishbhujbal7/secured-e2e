package com.zerotrust.server.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class AuditServiceTest {

    private final AuditService auditService = new AuditService();

    @Test
    void testLogConnection(CapturedOutput output) {
        auditService.logConnection("client-1", "session-1", "127.0.0.1");
        assertThat(output.getOut()).contains("[AUDIT] CONNECTION: Client 'client-1' connected from 127.0.0.1");
    }

    @Test
    void testLogAuthenticationSuccess(CapturedOutput output) {
        auditService.logAuthenticationSuccess("client-1", "session-1");
        assertThat(output.getOut()).contains("[AUDIT] AUTH_SUCCESS: Client 'client-1' authenticated");
    }

    @Test
    void testLogMessageRouted(CapturedOutput output) {
        auditService.logMessageRouted("sender", "receiver", 100);
        assertThat(output.getOut()).contains("[AUDIT] MESSAGE_ROUTED: From 'sender' to 'receiver' (Size: 100 bytes)");
    }

    @Test
    void testLogVaultRegistrationSuccess(CapturedOutput output) {
        auditService.logVaultRegistrationSuccess("binding-123");
        assertThat(output.getOut())
                .contains("[AUDIT] VAULT_REG_SUCCESS: Server registered with Vault (BindingID: binding-123)");
    }
}
