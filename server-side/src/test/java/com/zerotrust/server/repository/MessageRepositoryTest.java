package com.zerotrust.server.repository;

import com.zerotrust.server.model.MessageEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for MessageRepository - Phase 4
 */
@DataJpaTest
class MessageRepositoryTest {

    @Autowired
    private MessageRepository messageRepository;

    @Test
    void testSaveMessage() {
        MessageEntity message = MessageEntity.builder()
                .sender("user1")
                .receiver("user2")
                .payload("encrypted-payload")
                .delivered(false)
                .build();

        MessageEntity saved = messageRepository.save(message);

        assertNotNull(saved.getId());
        assertEquals("user1", saved.getSender());
        assertEquals("user2", saved.getReceiver());
        assertFalse(saved.getDelivered());
        assertNotNull(saved.getTimestamp());
    }

    @Test
    void testFindUndeliveredMessages() {
        // Create undelivered messages for user2
        messageRepository.save(MessageEntity.builder()
                .sender("user1")
                .receiver("user2")
                .payload("message1")
                .delivered(false)
                .build());

        messageRepository.save(MessageEntity.builder()
                .sender("user3")
                .receiver("user2")
                .payload("message2")
                .delivered(false)
                .build());

        // Create delivered message
        messageRepository.save(MessageEntity.builder()
                .sender("user1")
                .receiver("user2")
                .payload("message3")
                .delivered(true)
                .build());

        List<MessageEntity> undelivered = messageRepository
                .findByReceiverAndDeliveredFalseOrderByTimestampAsc("user2");

        assertEquals(2, undelivered.size());
        assertTrue(undelivered.stream().noneMatch(MessageEntity::getDelivered));
    }

    @Test
    void testCountUndeliveredMessages() {
        messageRepository.save(MessageEntity.builder()
                .sender("user1")
                .receiver("user2")
                .payload("message1")
                .delivered(false)
                .build());

        messageRepository.save(MessageEntity.builder()
                .sender("user1")
                .receiver("user2")
                .payload("message2")
                .delivered(false)
                .build());

        long count = messageRepository.countByReceiverAndDeliveredFalse("user2");
        assertEquals(2, count);
    }

    @Test
    void testDeleteOldMessages() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(7);

        // Old message
        MessageEntity oldMessage = MessageEntity.builder()
                .sender("user1")
                .receiver("user2")
                .payload("old-message")
                .delivered(false)
                .build();
        oldMessage.setTimestamp(cutoff.minusDays(1));
        messageRepository.save(oldMessage);

        // Recent message
        messageRepository.save(MessageEntity.builder()
                .sender("user1")
                .receiver("user2")
                .payload("recent-message")
                .delivered(false)
                .build());

        messageRepository.deleteMessagesOlderThan(cutoff);

        List<MessageEntity> remaining = messageRepository.findByDeliveredFalse();
        assertEquals(1, remaining.size());
        assertEquals("recent-message", remaining.get(0).getPayload());
    }
}
