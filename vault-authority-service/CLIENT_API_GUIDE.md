# Vault Client Integration Guide

This document defines the exact protocols, JSON structures, and cryptographic techniques required to interact with the Vault Authority Service.

## 1. Request Structure (Canonical Order)

Consistency in JSON field ordering is NOT required by the server (it's a JSON parser), but the **Signature String** construction MUST follow the exact canonical order specified below.

### Endpoint: `POST /client/attest/verify`

**Request Body (JSON):**
```json
{
  "clientNonce": "BASE64_RANDOM_16_BYTES",
  "targetDomain": "app.example.com",
  "clientSigningPublicKey": "BASE64_ED25519_PUBLIC_KEY",
  "clientEncryptionPublicKey": "BASE64_X25519_PUBLIC_KEY",
  "timestamp": 1738240000000,
  "tlsVersions": ["TLSv1.3"],
  "cipherSuites": ["TLS_AES_128_GCM_SHA256"],
  "dnsPreference": false,
  "signature": "BASE64_SIGNATURE"
}
```

---

## 2. Signature Calculation (The "Message")

The client must sign a UTF-8 encoded string constructed by concatenating fields in this exact order:

`Message = clientNonce + targetDomain + clientSigningPublicKey + clientEncryptionPublicKey + timestamp + tlsStr + cipherStr + dnsStr`

| Field | Description | Format |
| :--- | :--- | :--- |
| `clientNonce` | Random Base64 string | Raw string |
| `targetDomain` | FQDN of target | Raw string |
| `clientSigningPublicKey` | Ed25519 Public Key (Base64) | Raw string |
| `clientEncryptionPublicKey` | X25519 Public Key (Base64) | Raw string |
| `timestamp` | Current epoch millis | String (e.g., "1738240000000") |
| `tlsStr` | TLS Versions | Java `List.toString()` e.g., `["TLSv1.3"]` |
| `cipherStr` | Cipher Suites | Java `List.toString()` e.g., `["TLS_AES_128_GCM_SHA256"]` |
| `dnsStr` | DNS Preference | `"true"` or `"false"` (lowercase) |

> [!IMPORTANT]
> **Java List Formatting**: Collections must be formatted as `[Value1, Value2]` with a space after the comma. Empty lists are `[]`.

---

## 3. Response Structure

**Response Body (JSON):**
```json
{
  "attestation": "BASE64_ENCRYPTED_BLOB",
  "vaultIdentity": "BASE64_VAULT_ED25519_PUBLIC_KEY"
}
```

---

## 4. Decryption Technique (X25519 + HKDF + AES-GCM)

The `attestation` blob is encrypted using a session key derived via **HKDF-SHA256** from an **X25519** shared secret.

### Step 1: ECDH Shared Secret
- Generate a shared secret using your **Client X25519 Private Key** and the **Vault X25519 Public Key**.
- *Note: Obtain Vault's X25519 Public Key from `/vault/identity` endpoint.*

### Step 2: Key Derivation (HKDF)
Use HKDF-SHA256 with the following parameters:
- **IKM (Input Key Material)**: The X25519 Shared Secret (raw bytes).
- **Salt**: The `clientNonce` (decode from Base64 to raw bytes).
- **Info**: `"vault-attestation-encryption-v1"` (UTF-8 bytes).
- **Length**: 32 bytes (for AES-256).

### Step 3: Decryption
- The `attestation` blob (Base64 decoded) has the structure: `[IV (12 bytes)] + [Ciphertext]`.
- Use **AES-256-GCM** with **No Padding**.
- Tag size is **128 bits**.

---

## 5. Attestation Blob Contents

Once decrypted, the blob is a signed bundle:
`JSON_PAYLOAD|SIG:BASE64_VAULT_SIGNATURE`

**Payload Schema:**
```json
{
  "domain": "target.com",
  "client": "CLIENT_SIGNING_PUB_KEY",
  "vault": "VAULT_SIGNING_PUB_KEY",
  "timestamp": 1738240000000,
  "tls": ["TLSv1.3"],
  "ciphers": ["TLS_AES_128_GCM_SHA256"],
  "ip": ""
}
```note: ip address is only provided by vault when dnsPreference : true

Verify the `SIG` using the `vaultIdentity` (Ed25519) provided in the response.
