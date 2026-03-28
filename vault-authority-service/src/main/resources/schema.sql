CREATE DATABASE IF NOT EXISTS vault_authority_db;
USE vault_authority_db;

CREATE TABLE IF NOT EXISTS server_bindings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    domain_hash BINARY(32) NOT NULL,
    binding_data_enc BLOB NOT NULL,
    server_public_key_enc BLOB NOT NULL,
    policy_enc BLOB,
    status VARCHAR(20) DEFAULT 'ACTIVE',
    created_at BIGINT NOT NULL,
    expires_at BIGINT NOT NULL,
    INDEX idx_domain_hash (domain_hash)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS registration_attempts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    source_ip VARCHAR(50) NOT NULL,
    domain VARCHAR(255),
    error_reason TEXT,
    `timestamp` BIGINT NOT NULL,
    INDEX idx_source_ip (source_ip)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ip_blacklist (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ip_address VARCHAR(50) NOT NULL UNIQUE,
    reason TEXT,
    blocked_at BIGINT NOT NULL,
    INDEX idx_ip_address (ip_address)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS server_blacklist (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    domain_hash BINARY(32) NOT NULL UNIQUE,
    reason TEXT,
    blocked_at BIGINT NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS security_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    source_ip VARCHAR(50) NOT NULL,
    event_type VARCHAR(50) NOT NULL,
    severity VARCHAR(20) DEFAULT 'INFO',
    details TEXT,
    `timestamp` BIGINT NOT NULL,
    INDEX idx_security_ip (source_ip),
    INDEX idx_security_timestamp (timestamp)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS transparency_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_type VARCHAR(50) NOT NULL,
    data_hash BINARY(32) NOT NULL,
    leaf_hash BINARY(32),
    prev_root_hash BINARY(32),
    signature BLOB NOT NULL,
    metadata TEXT,
    `timestamp` BIGINT NOT NULL,
    INDEX idx_timestamp (timestamp)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS merkle_roots (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    root_hash BINARY(32) NOT NULL,
    last_log_id BIGINT NOT NULL,
    tree_size BIGINT NOT NULL,
    signature BLOB NOT NULL,
    `timestamp` BIGINT NOT NULL UNIQUE
) ENGINE=InnoDB;
