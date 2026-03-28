package com.example.client.db;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

@Component
public class DatabaseManager {

    @Value("${spring.datasource.url}")
    private String dbUrl;

    @PostConstruct
    public void init() {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            // Client Identity Table
            stmt.execute("CREATE TABLE IF NOT EXISTS client_identity (" +
                    "id INTEGER PRIMARY KEY CHECK (id = 1), " + // Only one identity per client
                    "signing_priv_key BLOB NOT NULL, " +
                    "signing_pub_key BLOB NOT NULL, " +
                    "encryption_priv_key BLOB NOT NULL, " +
                    "encryption_pub_key BLOB NOT NULL, " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                    ")");

            // Vault Trust Table
            stmt.execute("CREATE TABLE IF NOT EXISTS vault_trust (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "vault_signing_pub_key BLOB NOT NULL, " +
                    "vault_encryption_pub_key BLOB, " +
                    "trusted_since TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                    ")");

            // Cached Attestations
            stmt.execute("CREATE TABLE IF NOT EXISTS attestations (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "domain TEXT NOT NULL, " +
                    "blob BLOB NOT NULL, " +
                    "expires_at TIMESTAMP NOT NULL, " +
                    "UNIQUE(domain)" +
                    ")");

            // Nonce Replay Protection
            stmt.execute("CREATE TABLE IF NOT EXISTS nonces (" +
                    "nonce_val TEXT PRIMARY KEY, " +
                    "used_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                    ")");

            // Handshake State (Temporary, but survived restarts if needed)
            stmt.execute("CREATE TABLE IF NOT EXISTS handshake_sessions (" +
                    "peer_id TEXT PRIMARY KEY, " +
                    "nonce_own BLOB, " +
                    "nonce_peer BLOB, " +
                    "ephemeral_priv_key BLOB, " +
                    "status TEXT, " +
                    "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                    ")");
            
            // Chat History Table
            stmt.execute("CREATE TABLE IF NOT EXISTS chat_history (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "peer_id TEXT NOT NULL, " +
                    "message_text TEXT NOT NULL, " +
                    "is_me INTEGER NOT NULL, " +
                    "timestamp TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                    ")");

            // Session Keys Table
            stmt.execute("CREATE TABLE IF NOT EXISTS session_keys (" +
                    "peer_id TEXT PRIMARY KEY, " +
                    "key_blob BLOB NOT NULL, " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
                    ")");

        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize database schema", e);
        }
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(dbUrl);
    }
}
