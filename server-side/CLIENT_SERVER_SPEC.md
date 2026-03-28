# Zero-Trust Server: Client Implementation Specification

This document provides all the necessary information for a client developer to integrate with the Zero-Trust Server. It covers connection protocols, WebSocket messaging, and the REST API.

---

## 1. Server Overview

The Zero-Trust Server acts as a secure relay and signaling hub for decentralized communication. It enforces strict TLS standards, integrates with a Vault for identity/attestation, and provides real-time message routing between multiple clients.

### Key Features
- **End-to-End Encryption (E2E)**: The server never decrypts message payloads; it only relays them.
- **Offline Messaging**: Messages sent to offline clients are queued and delivered upon their next connection.
- **Strict Security**: Connections without valid authentication (AUTH) are automatically terminated.
- **Multi-Port TLS**: Supports different TLS versions (1.2 and 1.3) on separate ports for varying security needs.

---

## 2. Connection Details

### Host and Ports
- **Host**: `localhost` (default)
- **Port 8443**: Standard secure port (TLS 1.2).
- **Port 9443**: High-security port (TLS 1.3).

> [!IMPORTANT]
> All connections MUST use TLS (HTTPS/WSS). Plaintext HTTP or WS connections will be rejected.

---

## 3. WebSocket Protocol (`/ws`)

The WebSocket interface is the primary channel for real-time communication between clients.

### 3.1 Connection Lifecycle
1. **Connect**: Establish a WSS connection to `wss://<host>:<port>/ws`.
2. **Authenticate**: Within **10 seconds**, the client must send an `AUTH` message.
3. **Registration**: Once authenticated, the server registers the session and delivers any pending offline messages.
4. **Communicate**: Exchange `MESSAGE` packets with other clients.
5. **Heartbeat**: Standard WebSocket ping/pong handles liveness (managed by the browser/client-lib).

### 3.2 Message Formats (JSON)

All WebSocket messages follow a polymorphic structure with a mandatory `"type"` field.

#### A. Authentication Request (`AUTH`)
**Must be the first message sent.**

```json
{
  "type": "AUTH",
  "clientId": "unique-client-id-123"
}
```

#### B. Chat Message (`MESSAGE`)
Used to send data to another client.

```json
{
  "type": "MESSAGE",
  "from": "sender-id",
  "to": "recipient-id",
  "payload": "CLIENT_ENCRYPTED_BLOB"
}
```
**Constraints**:
- **Payload Size**: Maximum **64KB**.
- **Sender/Recipient**: `from` and `to` MUST be different.

> [!NOTE]
> The `payload` should be an encrypted string (e.g., Base64 encoded). The server does not inspect or validate the payload content.

#### C. Server Acknowledgment (`ACK`)
The server sends this in response to `AUTH` or `MESSAGE`.

```json
{
  "type": "ACK",
  "status": "SUCCESS" | "ERROR",
  "message": "Descriptive message (e.g., 'Authentication successful')"
}
```

---

## 4. REST API Reference

The server provides several endpoints for health monitoring and security reporting.

### 4.1 Health Check
**Endpoint**: `GET /api/health`

Returns the current status of the server.
```json
{
  "status": "UP",
  "service": "zero-trust-server",
  "version": "1.0.0",
  "timestamp": "2024-05-20T10:00:00Z"
}
```

### 4.2 TLS Status
**Endpoint**: `GET /api/health/tls`

Provides details about the configured TLS endpoints and cipher suites.

### 4.3 Session Statistics
**Endpoint**: `GET /api/health/sessions`

Returns the count of currently active WebSocket sessions.

### 4.4 Vault Complaint API
**Endpoint**: `POST /api/vault/complaint`

Used by clients (via Vault) to report if the server is not meeting requested security policies.

**Request Body**:
```json
{
  "clientId": "client-id",
  "requestedTlsVersion": "TLSv1.3",
  "requestedCiphers": ["TLS_AES_256_GCM_SHA384"],
  "reason": "Policy mismatch"
}
```

---

## 5. Multi-Client Communication Flow

### 5.1 Real-time Routing Flow
The server facilitates communication between `Client A` and `Client B` as follows:

```mermaid
sequenceDiagram
    participant A as Client A
    participant S as Server
    participant B as Client B

    Note over A, S: Connection established (WSS)
    A->>S: {"type": "AUTH", "clientId": "A"}
    S-->>A: {"type": "ACK", "status": "SUCCESS"}

    Note over B, S: Connection established (WSS)
    B->>S: {"type": "AUTH", "clientId": "B"}
    S-->>B: {"type": "ACK", "status": "SUCCESS"}

    A->>S: {"type": "MESSAGE", "from": "A", "to": "B", "payload": "..."}
    S->>B: {"type": "MESSAGE", "from": "A", "to": "B", "payload": "..."}
    S-->>A: {"type": "ACK", "status": "SUCCESS"}
```

### 5.2 Precise E2E Handshake (X25519 + Ed25519)
The server acts as a signaling relay for this 4-phase handshake. Both clients must have an Ed25519 keypair (Identity) and an X25519 keypair (derived or independent).

#### Phase 1: Handshake Initiation (Client A → Client B)
Client A generates an `ephemeralX25519` keypair and a `handshakeNonceA`.

```json
{
  "type": "MESSAGE",
  "from": "A",
  "to": "B",
  "payload": {
    "type": "E2E_INIT",
    "ephemeralPubKey": "BASE64_X25519_PUB_A",
    "nonce": "BASE64_NONCE_A",
    "signature": "BASE64_SIG"
  }
}
```
**Signature covers**: `"E2E_INIT" + ephemeralPubKey + nonce + A_signingPubKey + B_signingPubKey` (Ed25519).

#### Phase 2: Handshake Response (Client B → Client A)
Client B verifies A's signature, generates its own `ephemeralX25519` keypair, `handshakeNonceB`, and computes the `sharedSecret`.

```json
{
  "type": "MESSAGE",
  "from": "B",
  "to": "A",
  "payload": {
    "type": "E2E_RESPONSE",
    "ephemeralPubKey": "BASE64_X25519_PUB_B",
    "nonce": "BASE64_NONCE_B",
    "signature": "BASE64_SIG"
  }
}
```
**Signature covers**: `"E2E_RESPONSE" + ephemeralPubKey + nonce + nonceA + B_signingPubKey + A_signingPubKey` (Ed25519).

#### Phase 3: Key Derivation (Both Clients)
Both clients compute the `sharedSecret = X25519(own_priv, peer_pub)` and derive the session key:
```
sessionKey = HKDF-SHA256(
  IKM   = sharedSecret,
  salt  = nonceA || nonceB,
  info  = "client-to-client-e2e-v1",
  len   = 32
)
```

#### Phase 4: Secure Messaging
All future `MESSAGE` payloads use authenticated encryption:
```json
{
  "type": "MESSAGE",
  "from": "A",
  "to": "B",
  "payload": "AES_GCM(sessionKey, plaintext)"
}
```

> [!NOTE]
> All signatures use Ed25519. Encryption uses AES-256-GCM. Forward secrecy is guaranteed by ephemeral X25519 keys.

### 5.3 Offline Handling
If `Client B` is offline when `Client A` sends a message:
1. Server receives message for `B`.
2. Server detects `B` is offline.
3. Server stores message in the database.
4. When `B` connects and sends `AUTH`, the server immediately pushes all queued messages to `B`.

---

## 6. Implementation Notes for Clients

1. **Protocol Selection**: Use Port `9443` for TLS 1.3 whenever possible.
2. **Error Handling**: Monitor `ACK` messages for `status: "ERROR"`. If authentication fails, the server will close the connection.
3. **Payload Security**: Since the server is a relay, clients MUST implement an E2E handshake (see Section 5.2) before exchanging encrypted `MESSAGE` payloads.
4. **Resilience**: Implement exponential backoff for re-establishing WebSocket connections after a network failure.

### 6.1 Reference Implementation
A sample HTML/JavaScript test client is available in the codebase at:
`[test/test-websocket.html](file:///home/shubham/Downloads/server-side/test/test-websocket.html)`

You can use this as a starting point for your client-side implementation.
