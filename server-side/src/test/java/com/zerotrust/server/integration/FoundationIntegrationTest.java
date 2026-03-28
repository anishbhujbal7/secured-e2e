package com.zerotrust.server.integration;

import com.zerotrust.server.model.ClientEntity;
import com.zerotrust.server.model.MessageEntity;
import com.zerotrust.server.repository.ClientRepository;
import com.zerotrust.server.repository.MessageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for Phases 1-5: Foundation & Security Infrastructure
 * 
 * Tests:
 * - Database connectivity
 * - Entity persistence
 * - Repository operations
 * - Transaction management
 */
@SpringBootTest
@ActiveProfiles("test")
class FoundationIntegrationTest {

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Test
    void testDatabaseConnectivity() {
        assertNotNull(clientRepository);
        assertNotNull(messageRepository);
    }

    @Test
    void testClientEntityPersistence() {
        ClientEntity client = ClientEntity.builder()
                .clientId("integration-test-user")
                .connected(true)
                .lastSeen(LocalDateTime.now())
                .build();

        ClientEntity saved = clientRepository.save(client);

        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt());
        assertEquals("integration-test-user", saved.getClientId());

        clientRepository.delete(saved);
    }

    @Test
    void testMessageEntityPersistence() {
        MessageEntity message = MessageEntity.builder()
                .sender("sender1")
                .receiver("receiver1")
                .payload("test-payload")
                .delivered(false)
                .build();

        MessageEntity saved = messageRepository.save(message);

        assertNotNull(saved.getId());
        assertNotNull(saved.getTimestamp());
        assertFalse(saved.getDelivered());

        messageRepository.delete(saved);
    }

    @Test
    void testTransactionalBehavior() {
        // Create client
        ClientEntity client = ClientEntity.builder()
                .clientId("transactional-test")
                .connected(true)
                .lastSeen(LocalDateTime.now())
                .build();
        clientRepository.save(client);

        // Create messages for client
        MessageEntity msg1 = MessageEntity.builder()
                .sender("user1")
                .receiver("transactional-test")
                .payload("msg1")
                .delivered(false)
                .build();

        MessageEntity msg2 = MessageEntity.builder()
                .sender("user2")
                .receiver("transactional-test")
                .payload("msg2")
                .delivered(false)
                .build();

        messageRepository.save(msg1);
        messageRepository.save(msg2);

        // Verify
        List<MessageEntity> messages = messageRepository
                .findByReceiverAndDeliveredFalseOrderByTimestampAsc("transactional-test");

        assertEquals(2, messages.size());

        // Cleanup
        messageRepository.deleteAll(messages);
        clientRepository.delete(client);
    }
}
