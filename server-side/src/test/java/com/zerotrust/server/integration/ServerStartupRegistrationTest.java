package com.zerotrust.server.integration;

import com.zerotrust.server.service.MockVaultAuthority;
import com.zerotrust.server.service.VaultRegistrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public class ServerStartupRegistrationTest {

    @Autowired
    private VaultRegistrationService vaultRegistrationService;

    @Autowired
    private MockVaultAuthority vaultAuthority;

    @Value("${app.server.domain}")
    private String serverDomain;

    @Test
    void testServerAutomaticRegistrationOnStartup() {
        // Give the server a moment to complete startup registration if it's async
        // (though PostConstruct is sync)

        assertTrue(vaultRegistrationService.isRegistered(), "Server should be registered with Vault");
        assertTrue(vaultAuthority.isDomainRegistered(serverDomain),
                "Mock Vault should have record of the server registration");
    }
}
