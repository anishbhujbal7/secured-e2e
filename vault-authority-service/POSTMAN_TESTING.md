# Postman Testing Guide: Vault Authority (Hardened Edition)

This guide provides step-by-step instructions for testing the **Vault Authority Service** using Postman. It covers the **Independent Key Architecture**, **Hardened Nonce** mechanisms, and the full lifecycle of **Server Registration** and **Client Attestation**.

## 🏗️ Architecture Overview

The system uses a Challenge-Response mechanism to verify identities without sharing private keys.

```mermaid
sequenceDiagram
    participant P as Postman
    participant H as Helper Script (Python)
    participant V as Vault Authority (Java)

    Note over P,H: Phase 1: Identity Generation
    H->>H: Generate Ed25519 & X25519 Keys
    
    Note over P,V: Phase 2: Server Registration
    P->>V: POST /server/register/initiate (Public Keys)
    V-->>P: 200 OK (Nonce)
    P->>H: Provide Nonce
    H->>H: Sign (Nonce + Binding Hash)
    H-->>P: Signature
    P->>V: POST /server/register/complete (Signature)
    V-->>P: 200 OK (Registration Success)

    Note over P,V: Phase 3: Client Attestation
    P->>H: Generate Client Signature
    H-->>P: Client JSON Payload
    P->>V: POST /client/attest/verify
    V-->>P: 200 OK (Attestation Token)
```

---

## 🛠️ 1. Prerequisites

### Server State
- **Vault Authority**: Running on `http://localhost:8081`.
- **Database**: MySQL running with `vault_authority_db` created.

### Tools Needed
- **Postman**: For sending HTTP requests.
- **Python 3**: To run the signing helper script (`postman_helper.py`).
- **Dependencies**:
  ```powershell
  pip install cryptography
  ```

---

## ⚙️ 2. Postman Environment Setup (Recommended)

To make testing easier, create a **Postman Environment** and add these variables:
- `base_url`: `http://localhost:8081`
- `signing_pub`: (Leave empty, fill later)
- `encryption_pub`: (Leave empty, fill later)
- `nonce`: (Leave empty, fill later)

Use `{{base_url}}` in your request URLs to avoid repetition.

---

## 🔐 3. Server Registration Flow

### Step A: Generate Keys & Binding Hash
Run the helper script:
```powershell
python postman_helper.py
```
1.  The script will output `Signing Public Key` and `Encryption Public Key`.
2.  Enter your domain (e.g., `vault.internal`).
3.  The script will display the **Initiate Registration** JSON.

### Step B: Initiate Registration
**Endpoint**: `POST {{base_url}}/server/register/initiate`

**Body (JSON)**:
Copy the JSON from the script output, or use this structure (ensure `expiresAt` matches):
```json
{
    "domain": "vault.internal",
    "serverSigningPublicKey": "PASTE_SIGNING_PUB_BASE64",
    "serverEncryptionPublicKey": "PASTE_ENCRYPTION_PUB_BASE64",
    "policy": "null",
    "expiresAt": 1770000000000,
    "supportedTlsVersions": ["TLSv1.3"],
    "supportedCipherSuites": ["TLS_AES_256_GCM_SHA384"]
}
```
> [!IMPORTANT]
> The `expiresAt` value must match the one used by the script exactly, as it is factored into the cryptographic signature.
- **Action**: Copy the `nonce` from the response.

### Step C: Sign the Challenge
1.  Go back to the terminal where the script is running.
2.  **Paste** the `nonce` when prompted.
3.  The script will display the **Complete Registration** JSON.

### Step D: Complete Registration
**Endpoint**: `POST {{base_url}}/server/register/complete`

**Body (JSON)**:
Copy the second JSON block from the script output (after entering the nonce):
```json
{
    "nonce": "PASTE_NONCE_FROM_RESPONSE",
    "domain": "vault.internal",
    "serverSigningPublicKey": "PASTE_SIGNING_PUB_BASE64",
    "serverEncryptionPublicKey": "PASTE_ENCRYPTION_PUB_BASE64",
    "signature": "PASTE_SIGNATURE_FROM_SCRIPT",
    "policy": "null",
    "expiresAt": 1770000000000,
    "supportedTlsVersions": ["TLSv1.3"],
    "supportedCipherSuites": ["TLS_AES_256_GCM_SHA384"]
}
```
- **Success**: Response `200 OK` with `"Server registered successfully"`.

---

## 🛡️ 4. Client Attestation Flow

This simulates a client requesting proof to connect to the server we just registered.

### Step A: Generate Attestation Request
The helper script automatically proceeds to **SECTION 2: CLIENT ATTESTATION** after registration steps. It generates a signed request for you.

### Step B: Verify & Issue Attestation
**Endpoint**: `POST {{base_url}}/client/attest/verify`

**Body (JSON)**:
```json
{
  "clientNonce": "...",
  "targetDomain": "vault.internal",
  "clientSigningPublicKey": "...",
  "clientEncryptionPublicKey": "...",
  "timestamp": 1737546115931,
  "signature": "...",
  "tlsVersions": [],
  "cipherSuites": [],
  "dnsPreference": false
}
```
- **Success**: Response `200 OK` containing a Base64-encoded `attestation` token and the `vaultIdentity`.

---

## 📊 5. Transparency & Audit

The Vault maintains an immutable log of all registration and attestation events.

### View Audit Logs
**Endpoint**: `GET {{base_url}}/audit/logs?page=0&size=10`
- Look for `SERVER_REGISTERED` and `ATTESTATION_ISSUED` events.
- Check the `prevRootHash` - it creates a cryptographic chain.

### Get Latest Merkle Root
**Endpoint**: `GET {{base_url}}/audit/latest-root`
- Returns the current state hash of the entire log, signed by the Vault's private key.

---

## 🔍 6. Troubleshooting

| Status | Error Message | Solution |
| :--- | :--- | :--- |
| `403` | `Request timestamp outside window` | Ensure your system clock is in sync. The window is ±5 minutes. |
| `403` | `Nonce reuse detected` | You cannot use the same nonce twice. Run the script again for a fresh flow. |
| `403` | `Invalid client signature` | Check that the `postman_helper.py` output matches the domain and keys exactly. |
| `404` | `Target server not registered` | Complete Section 3 (Server Registration) for that domain first. |
| `500` | `Internal Server Error` | Check the Java console logs for database connection or cryptographic errors. |

---

## 📖 Field Glossary

| Field | Purpose |
| :--- | :--- |
| `domain` | The logical DNS name of the server being protected. |
| `serverSigningPublicKey` | Ed25519 key used to verify the server's identity. |
| `serverEncryptionPublicKey` | X25519 key used for secure data exchange with this server. |
| `nonce` | A cryptographically strong random value to prevent replay attacks. |
| `signature` | A digital signature proving ownership of the corresponding private key. |
