package com.zerotrust.server.service;

import com.zerotrust.server.config.TlsConfig;
import com.zerotrust.server.config.TlsProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ResourceLoader;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@ExtendWith(MockitoExtension.class)
class VaultRegistrationServiceTest {

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private TlsConfig.TlsEndpointInfo tlsEndpointInfo;

    @Mock
    private ResourceLoader resourceLoader;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private VaultRegistrationService vaultRegistrationService;

    @BeforeEach
    void setUp() {
        // No stubbing here to avoid UnnecessaryStubbingException
    }

    @Test
    void testServiceInstantiation() {
        // Verified that service can be instantiated with mocked dependencies.
        assertNotNull(vaultRegistrationService);
    }
}
