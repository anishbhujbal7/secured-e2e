# Vault Server API Specification

This document defines the canonical JSON structures and cryptographic protocols for registering a server with the Vault Authority Service. Consistency in these structures is critical for signature verification.

## 1. Registration Protocol Flow

The registration process follows a two-phase challenge-response protocol:
1. **Initiate**: Server sends metadata and public keys; Vault returns a unique nonce and its own identity.
2. **Complete**: Server signs a combined token (Nonce + Binding Hash) and sends it back to Vault to finalize the registration.

---

## 2. Phase 1: Registration Initiation

**Endpoint**: `POST /server/register/initiate`

### Request Body (JSON)
The server sends its public keys and operational parameters.

```json
{
  "domain": "pqr.com",
  "serverSigningPublicKey": "BASE64_ED25519_PUBLIC_KEY",
  "serverEncryptionPublicKey": "BASE64_X25519_PUBLIC_KEY",
  "policy": "null",
  "expiresAt": 1771111111000,
  "supportedTlsVersions": ["TLSv1.3"],
  "supportedCipherSuites": ["TLS_AES_256_GCM_SHA384"]
}
```

| Field | Type | Description |
| :--- | :--- | :--- |
| `domain` | String | The FQDN of the server. |
| `serverSigningPublicKey` | String | Base64 encoded **Ed25519** public key. |
| `serverEncryptionPublicKey` | String | Base64 encoded **X25519** public key. |
| `policy` | String | Access policy (use `"null"` if none). |
| `expiresAt` | Long | Expiration timestamp in milliseconds since epoch. |
| `supportedTlsVersions` | Array | List of supported TLS versions. |
| `supportedCipherSuites` | Array | List of supported cipher suites. |

### Response Body (JSON)
Vault returns a challenge nonce and its own signing key.

```json
{
  "nonce": "SERVER_SPECIFIC_CHALLENGE_NONCE",
  "vaultIdentity": "BASE64_VAULT_SIGNING_PUBLIC_KEY"
}
```

---

## 3. Cryptographic Requirements (Canonical Structure)

Before completing the registration, the server must generate a signature. This requires two steps:

### A. Calculate Binding Hash
The "Binding Hash" ensures that the server parameters cannot be tampered with between Initiation and Completion.

1. **Sort** `supportedTlsVersions` and `supportedCipherSuites` alphabetically.
2. **Construct** the raw binding string using the pipe (`|`) delimiter:
   `domain|signingPubKey|encryptionPubKey|policy|expiresAt|tlsVersions|cipherSuites`
   > [!IMPORTANT]
   > The `tlsVersions` and `cipherSuites` must be formatted as Java `ArrayList.toString()`, e.g., `["TLSv1.3"]` or `["CipherA", "CipherB"]` (including brackets and space after comma).
3. **Hash** the UTF-8 encoded string using **SHA-256**.
4. **Encode** the result in **Base64**.

### B. Generate Signature
1. **Concatenate** the `nonce` from Vault and the `bindingHash`:
   `Message = nonce + bindingHash`
2. **Sign** the UTF-8 encoded `Message` using the server's **Ed25519 Private Key**.
3. **Encode** the signature in **Base64**.

---

## 4. Phase 2: Registration Completion

**Endpoint**: `POST /server/register/complete`

### Request Body (JSON)
The request structure is identical to `InitiateRequest` but adds the `nonce` and the `signature`.

```json
{
  "nonce": "NONCE_FROM_VAULT",
  "signature": "BASE64_GENERATED_SIGNATURE",
  "domain": "pqr.com",
  "serverSigningPublicKey": "BASE64_ED25519_PUBLIC_KEY",
  "serverEncryptionPublicKey": "BASE64_X25519_PUBLIC_KEY",
  "policy": "null",
  "expiresAt": 1771111111000,
  "supportedTlsVersions": ["TLSv1.3"],
  "supportedCipherSuites": ["TLS_AES_256_GCM_SHA384"]
}
```

### Verification Logic on Vault
Vault will:
1. Re-calculate the `Binding Hash` from the provided fields.
2. Verify the `nonce` is valid and not yet consumed.
3. Verify the `signature` against the `serverSigningPublicKey` using the `nonce + bindingHash` message.

---

## 5. Summary Table of Canonical Types

| Component | Format | Algorithm |
| :--- | :--- | :--- |
| **Signing Key** | Ed25519 | For Identity & Nonce Signing |
| **Encryption Key** | X25519 | For Attestation Data Encryption |
| **Hash** | SHA-256 | For Binding Validation |
| **Encoding** | Base64 | For all binary transmissions |
| **Timestamp** | Long | Milliseconds since Epoch |
