package com.zerotrust.server.repository;

import com.zerotrust.server.model.MessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository for managing message entities.
 */
@Repository
public interface MessageRepository extends JpaRepository<MessageEntity, Long> {

    /**
     * Find all undelivered messages for a specific receiver.
     * Used when a client reconnects to deliver offline messages.
     */
    List<MessageEntity> findByReceiverAndDeliveredFalseOrderByTimestampAsc(String receiver);

    /**
     * Mark a message as delivered.
     */
    @Modifying
    @Query("UPDATE MessageEntity m SET m.delivered = true WHERE m.id = :id")
    void markAsDelivered(@Param("id") Long id);

    /**
     * Delete all delivered messages (cleanup).
     */
    @Modifying
    @Query("DELETE FROM MessageEntity m WHERE m.delivered = true")
    void deleteDeliveredMessages();

    /**
     * Delete messages older than a specific date (TTL cleanup).
     */
    @Modifying
    @Query("DELETE FROM MessageEntity m WHERE m.timestamp < :cutoffDate")
    void deleteMessagesOlderThan(@Param("cutoffDate") LocalDateTime cutoffDate);

    /**
     * Count undelivered messages for a receiver.
     */
    long countByReceiverAndDeliveredFalse(String receiver);

    /**
     * Find all undelivered messages (for monitoring).
     */
    List<MessageEntity> findByDeliveredFalse();
}
