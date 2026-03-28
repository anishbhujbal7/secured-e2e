package com.zerotrust.server.repository;

import com.zerotrust.server.model.VaultComplaintEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository for managing Vault complaint entities.
 */
@Repository
public interface VaultComplaintRepository extends JpaRepository<VaultComplaintEntity, Long> {

    /**
     * Find recent complaints (within last N days).
     */
    @Query("SELECT v FROM VaultComplaintEntity v WHERE v.timestamp >= :since ORDER BY v.timestamp DESC")
    List<VaultComplaintEntity> findRecentComplaints(@Param("since") LocalDateTime since);

    /**
     * Find all complaints, ordered by most recent first.
     */
    List<VaultComplaintEntity> findAllByOrderByTimestampDesc();

    /**
     * Count complaints received in a time period.
     */
    long countByTimestampBetween(LocalDateTime start, LocalDateTime end);
}
