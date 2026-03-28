package com.zerotrust.server.repository;

import com.zerotrust.server.model.ClientEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for ClientRepository - Phase 4
 */
@DataJpaTest
class ClientRepositoryTest {

    @Autowired
    private ClientRepository clientRepository;

    @Test
    void testSaveAndFindClient() {
        ClientEntity client = ClientEntity.builder()
                .clientId("test-user-1")
                .connected(true)
                .lastSeen(LocalDateTime.now())
                .build();

        ClientEntity saved = clientRepository.save(client);

        assertNotNull(saved.getId());
        assertEquals("test-user-1", saved.getClientId());
        assertTrue(saved.getConnected());
    }

    @Test
    void testFindByClientId() {
        ClientEntity client = ClientEntity.builder()
                .clientId("test-user-2")
                .connected(false)
                .lastSeen(LocalDateTime.now())
                .build();

        clientRepository.save(client);

        Optional<ClientEntity> found = clientRepository.findByClientId("test-user-2");

        assertTrue(found.isPresent());
        assertEquals("test-user-2", found.get().getClientId());
        assertFalse(found.get().getConnected());
    }

    @Test
    void testFindConnectedClients() {
        // Create connected clients
        clientRepository.save(ClientEntity.builder()
                .clientId("connected-1")
                .connected(true)
                .lastSeen(LocalDateTime.now())
                .build());

        clientRepository.save(ClientEntity.builder()
                .clientId("connected-2")
                .connected(true)
                .lastSeen(LocalDateTime.now())
                .build());

        // Create disconnected client
        clientRepository.save(ClientEntity.builder()
                .clientId("disconnected-1")
                .connected(false)
                .lastSeen(LocalDateTime.now())
                .build());

        List<ClientEntity> connected = clientRepository.findByConnectedTrue();

        assertEquals(2, connected.size());
        assertTrue(connected.stream().allMatch(ClientEntity::getConnected));
    }

    @Test
    void testExistsByClientId() {
        clientRepository.save(ClientEntity.builder()
                .clientId("existing-user")
                .connected(true)
                .lastSeen(LocalDateTime.now())
                .build());

        assertTrue(clientRepository.existsByClientId("existing-user"));
        assertFalse(clientRepository.existsByClientId("non-existent-user"));
    }
}
