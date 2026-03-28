package com.zerotrust.server.service;

import com.zerotrust.server.model.VaultComplaintRequest;
import com.zerotrust.server.repository.VaultComplaintRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Arrays;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class VaultComplaintServiceTest {

    @Mock
    private VaultComplaintRepository vaultComplaintRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private VaultComplaintService vaultComplaintService;

    @Test
    void testProcessComplaint() {
        VaultComplaintRequest request = new VaultComplaintRequest();
        request.setClientId("test-client");
        request.setRequestedTlsVersion("TLSv1.1");
        request.setRequestedCiphers(Arrays.asList("OLD_CIPHER"));
        request.setReason("Insecure protocol");
        request.setTimestamp(LocalDateTime.now());

        vaultComplaintService.processComplaint(request);

        verify(vaultComplaintRepository).save(any());
        verify(auditService).logVaultComplaint(eq("test-client"), eq("TLSv1.1"), anyString());
    }
}
