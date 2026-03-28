package com.example.client.repository;

import com.example.client.model.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository for user management
 */
@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {

    /**
     * Find user by username and domain
     */
    Optional<UserEntity> findByUsernameAndDomain(String username, String domain);

    /**
     * Find user by identity ID
     */
    Optional<UserEntity> findByIdentityId(String identityId);

    /**
     * Check if username exists in domain
     */
    boolean existsByUsernameAndDomain(String username, String domain);
}
