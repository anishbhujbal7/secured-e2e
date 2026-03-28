package com.zerotrust.server.controller;

import com.zerotrust.server.config.TlsConfig.TlsEndpointInfo;
import com.zerotrust.server.config.TlsProperties;
import com.zerotrust.server.model.VaultRegistrationResponse;
import com.zerotrust.server.service.SessionRegistry;
import com.zerotrust.server.service.VaultRegistrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TlsEndpointInfo tlsEndpointInfo;

    @MockBean
    private SessionRegistry sessionRegistry;

    @MockBean
    private VaultRegistrationService vaultRegistrationService;

    @BeforeEach
    void setUp() {
        TlsProperties properties = new TlsProperties();
        TlsProperties.TlsEndpoint endpoint12 = new TlsProperties.TlsEndpoint();
        endpoint12.setPort(8443);
        endpoint12.setVersion("TLSv1.2");
        endpoint12.setCiphers(List.of("CIPHER1"));

        TlsProperties.TlsEndpoint endpoint13 = new TlsProperties.TlsEndpoint();
        endpoint13.setPort(9443);
        endpoint13.setVersion("TLSv1.3");
        endpoint13.setCiphers(List.of("CIPHER2", "CIPHER3"));

        properties.setEndpoints(List.of(endpoint12, endpoint13));
        when(tlsEndpointInfo.getTlsProperties()).thenReturn(properties);
    }

    @Test
    void testGetHealth() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("zero-trust-server"))
                .andExpect(jsonPath("$.version").value("1.0.0"));
    }

    @Test
    void testGetTlsStatus() throws Exception {
        mockMvc.perform(get("/api/health/tls"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.endpoints[0].port").value(8443))
                .andExpect(jsonPath("$.endpoints[0].version").value("TLSv1.2"))
                .andExpect(jsonPath("$.endpoints[1].port").value(9443))
                .andExpect(jsonPath("$.endpoints[1].version").value("TLSv1.3"));
    }

    @Test
    void testGetSessionStats() throws Exception {
        when(sessionRegistry.getActiveSessionCount()).thenReturn(42);

        mockMvc.perform(get("/api/health/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active_sessions").value(42))
                .andExpect(jsonPath("$.status").value("OPERATIONAL"));
    }

    @Test
    void testGetVaultStatus() throws Exception {
        VaultRegistrationResponse response = VaultRegistrationResponse.builder()
                .bindingId("test-binding")
                .expiresAt(LocalDateTime.now().plusDays(365))
                .build();

        when(vaultRegistrationService.isRegistered()).thenReturn(true);
        when(vaultRegistrationService.getCurrentBinding()).thenReturn(response);

        mockMvc.perform(get("/api/health/vault"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registered").value(true))
                .andExpect(jsonPath("$.bindingId").value("test-binding"));
    }
}
