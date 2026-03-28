package com.zerotrust.server.repository;

import com.zerotrust.server.model.ClientEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for managing client entities.
 */
@Repository
public interface ClientRepository extends JpaRepository<ClientEntity, Long> {

    /**
     * Find a client by their client ID.
     */
    Optional<ClientEntity> findByClientId(String clientId);

    /**
     * Find all currently connected clients.
     */
    List<ClientEntity> findByConnectedTrue();

    /**
     * Update connection status for a client.
     */
    @Modifying
    @Query("UPDATE ClientEntity c SET c.connected = :connected WHERE c.clientId = :clientId")
    void updateConnectionStatus(@Param("clientId") String clientId, @Param("connected") boolean connected);

    /**
     * Check if a client exists by client ID.
     */
    boolean existsByClientId(String clientId);
}
