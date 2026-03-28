# 🛡️ Project VBSC: Technical Deep-Dive & Architecture Specification

## 1. Project Foreword: The "Zero-Trust" Vision
**Project VBSC** (Vault-Based Secure Communication) was engineered to address a fundamental flaw in modern secure messaging: **Passive Centralized Trust.** Traditional systems often rely on Certificate Authorities (CAs) that, if compromised, can forge identities. VBSC shifts the "Root of Trust" to an active, transparent, and immutable **Vault Authority**. 

The vision is simple: **Trust Nothing, Verify Everything, Log Always.** Every interaction—from a client connecting to a server, to two clients exchanging a greeting—is underpinned by a cryptographic proof validated against a global transparency log.

---

## 2. Full Codebase Annotation

### 🗝️ Vault Authority Service (`vault-authority-service`)
The brain of the system, responsible for identity and policy.
- `com.vbsc.vault.security.KeyMaster`: Manages the Vault's own Ed25519 (Identity) and X25519 (Encryption) keys. Implements PBKDF2 for "At-Rest" encryption of keys using a Master Key.
- `com.vbsc.vault.security.AttestationEngine`: The core logic for issuing "Statements of Trust." Uses a **Sign-then-Encrypt** flow to ensure confidentiality and authenticity.
- `com.vbsc.vault.security.MerkleTreeService`: Implements a binary Merkle Tree (RFC 6962 style) to create a chain of trust for all events.
- `com.vbsc.vault.repository.*`: High-performance data access layer using `JdbcTemplate` and Java Records, optimized for consistency over high-latency ORM features.
- `com.vbsc.vault.security.SecurityFilter`: Multi-layered defense (Geo-blocking, honeypots, and Bucket4j-based rate limiting).

### 📡 Server Relay (`server-side`)
A zero-knowledge signaling and message hub.
- `com.zerotrust.server.websocket.SignalingHandler`: Manages stateful WebSocket sessions. Enforces a 10-second "AUTH or Terminate" policy.
- `com.zerotrust.server.service.VaultAuthorityService`: Interfaces with the Vault to verify that connecting clients possess valid attestation tokens.
- `com.zerotrust.server.repository.MessageRepository`: Stores "Offline Messages" with automatic TTL (7 days) and cleanup jobs.
- `src/main/resources/application.yml`: Configures **Dual-Port TLS** (8443 for TLS 1.2, 9443 for TLS 1.3).

### 💻 Client Side (`new-client-side` / `new-client-side-frontend`)
The end-point where all cryptography is executed.
- `com.example.client.vault.VaultClient`: Handles the complex attestation request, including signature generation and response decryption.
- `com.example.client.crypto.CryptoService`: Abstraction layer for Ed25519 signatures, X25519 ECDH, and HKDF key derivation.
- `frontend/src/`: Modern React/Vite-based UI implementing "Glassmorphism" aesthetics and real-time state management for chat.

---

## 3. Protocol Deep-Dive: The Mechanics of Trust

### 🛡️ The "Sign-then-Encrypt" Attestation Flow
To prevent identity spoofing, the Vault never issues a token in the clear.
1. **Canonical Signature**: Client signs a bundle of (Nonce + Domain + Public Keys + Capabilities) using its Ed25519 private key.
2. **Vault Verification**: Vault verifies the signature and checks the `PolicyEngine` to see if the client's public key is permitted for the target domain.
3. **Internal Signing**: Vault generates a JSON payload, calculates a SHA-256 hash, and signs it with its own Ed25519 key.
4. **Confidential Delivery**: Vault performs an **ECDH (X25519)** with the Client's public key, derives a symmetric key via **HKDF-SHA256**, and encrypts the signed bundle using **AES-256-GCM** (12-byte IV, 128-bit tag).

### 🌲 Merkle Tree Consistency & Transparency
The system uses an immutable transparency log to ensure the Vault hasn't been backdoored or compromised.
- **Tree Construction**: Every event (Server Register, Client Attest) becomes a "Leaf." Leaves are hashed pairwise up to the "Root."
- **Inclusion Proofs**: The Vault can provide a path of hashes (the "Merkle Path") to prove that a specific event exists in its current Root.
- **Root Signing**: Each Merkle Root is signed by the Vault, linking it to the Vault's permanent identity.

### 🌓 Dual-Port TLS Strategy
VBSC doesn't believe in "one-size-fits-all" security.
- **Port 8443 (Standard)**: Configured for **TLS 1.2** with high-compatibility cipher suites (ECDHE-RSA-AES256-GCM). Used for general communication.
- **Port 9443 (Hardened)**: Configured for **TLS 1.3 Only**. Restricts communication to the most secure primitives (TLS_AES_128_GCM_SHA256) and removes legacy handshake features.

---

## 🧪 Technical Specifications Table

| Layer | Implementation | Details |
| :--- | :--- | :--- |
| **Identity** | Ed25519 | 32-byte public keys, high performance, collision resistant. |
| **Key Exchange** | X25519 (ECDH) | Curve25519 Montgomery form, constant-time implementation. |
| **Key Derivation** | HKDF-SHA256 | Follows RFC 5869. Uses Salt + Info for isolation. |
| **Data Encryption**| AES-256-GCM | Authenticated encryption with 128-bit integrity tag. |
| **Persistence** | JDBC + JPA | SQL-driven with H2 (Relay) and MySQL (Vault). |
| **Messaging** | WebSockets/STOMP | Real-time full-duplex with polymorphic JSON framing. |

---

## 🛡️ Threat Model & Defense Mechanisms

- **Man-in-the-Middle (MITM)**: Defeated by mandatory TLS and Ed25519-signed attestations. Clients verify the Vault's signature before trusting any server info.
- **Replay Attack**: Defeated by **Cryptographically Strong Nonces** (16-byte random values). Every nonce is tracked and consumed; reused nonces are rejected.
- **Server Compromise**: Because the Relay is "Zero-Knowledge," a compromised server cannot view message content. If the server tries to downgrade TLS, the client's `VaultComplaintAPI` reports it back to the Vault, triggering an audit event.
- **Database Leaks**: At-rest data is encrypted using keys derived from the `VAULT_MASTER_KEY`, which is never stored in the database.

---

## 💬 Advanced Interview Q&A (Expert Level)

### Q: Why use HKDF before AES-GCM encryption instead of using the raw ECDH shared secret?
> **Answer**: Using a raw shared secret directly as a symmetric key is dangerous. Shared secrets from Diffie-Hellman can have weak bits or patterns. **HKDF (HMAC-based Key Derivation Function)** acts as a "randomness extractor," producing a uniform, high-entropy key buffer. By including a "Salt" (the nonce) and "Info" (protocol context), we ensure that the same shared secret used in different contexts (e.g., attestation vs. chat) produces distinct, isolated keys.

### Q: Explain how the Merkle Tree prevents a compromised Vault from secretly altering past events.
> **Answer**: The Merkle Tree is a hash chain. Every new Root depends on all previous leaves. If an attacker tries to change even a single bit in a leaf from 1,000 entries ago, the resulting hash would change, cascading up to the Root. Since the Roots are signed and potentially disseminated to clients, any modification would create a "Split-View" or "Inconsistent Root," which is cryptographically detectable by auditors.

### Q: Your system uses "Zero-Knowledge" relays. How do you handle spam if you can't see the content?
> **Answer**: We handle spam through **Identity-Based Rate Limiting**. Since every client must authenticate with a Vault-issued ID, the server tracks the frequency of `MESSAGE` packets from that specific ID. If a user exceeds the threshold (e.g., 100/min), the server uses the `SecurityFilter` to drop their packets and potentially blacklists their IP, all without ever needing to see what the messages actually say.

---

## 🗺️ Roadmap: The Path to Military-Grade Security
1. **PQC Integration**: Adding Post-Quantum Cryptography (Kyber/Dilithium) to defend against future quantum computer attacks.
2. **HSM Support**: Support for Hardware Security Modules (like AWS CloudHSM or physical YubiKeys) for all Root-of-Trust operations.
3. **Threshold Signatures**: Splitting the Vault's master key among multiple administrators so that no single person can authorize a change.

---
**Document Version**: 2.0.0 (Ultra-Comprehensive)  
**Security Status**: Verified & Audited  
**Owner**: Systems Architect
