# Manual Testing Guide: Vault Authority Service

This guide describes how to manually test the Vault Authority Service APIs using **Postman** and the **`postman_helper.py`** script.

## 1. Prerequisites

- **Postman**: Download and install [Postman](https://www.postman.com/downloads/).
- **Python 3**: Ensure Python 3 is installed.
- **Cryptography Library**: Install the required Python library:
  ```bash
  pip install cryptography
  ```

## 2. Setup

1.  **Import Postman Collection**:
    - Open Postman.
    - Click **Import** and select the [Vault_Authority_API.postman_collection.json](Vault_Authority_API.postman_collection.json) file.
2.  **Verify Server Connection**:
    - Ensure your Vault Authority Service is running (default: `http://localhost:8080`).
    - In Postman, check the `baseUrl` variable in the collection settings (it should be `http://localhost:8080`).

---

## 3. Server Registration Flow

Server registration is a two-step challenge-response process.

### Step 3.1: Generate Keys and Binding Values
Run the helper script to generate a new key pair and calculate the binding hash.
```bash
python3 postman_helper.py
```
- **Copy** the `Signing Public Key (Base64)`.
- **Copy** the `ExpiresAt (calculated)`.
- **Enter** your server domain (e.g., `myserver.com`) when prompted.

### Step 3.2: Initiate Registration
In Postman:
1.  Open **Server Registration > 1. Initiate Registration**.
2.  Go to the **Variables** tab of the Collection (click on "Vault Authority Service" in the left sidebar, then "Variables").
3.  Update the values:
    - `domain`: `myserver.com`
    - `serverPublicKey`: (Paste the key from Step 3.1)
    - `expiresAt`: (Paste the number from Step 3.1)
4.  Click **Send**.
5.  **Copy** the `nonce` from the JSON response.

### Step 3.3: Calculate Signature
Back in your terminal (where the script is running):
1.  **Paste** the `nonce` into the prompt: `Enter Nonce from /server/register/initiate response:`.
2.  The script will output a `Signature for /server/register/complete`.
3.  **Copy** this signature.

### Step 3.4: Complete Registration
In Postman:
1.  Go back to the Collection **Variables**.
2.  Update `nonce` and `signature` with the values you just obtained.
3.  Open **Server Registration > 2. Complete Registration**.
4.  Click **Send**.
5.  **Result**: You should receive a `200 OK` status.

---

## 4. Client Attestation Flow

### Step 4.1: Obtain Client Signature
The helper script already calculated values for attestation if you followed the prompts.
1.  **Copy** the `Client Nonce`, `Timestamp`, and `Signature for /client/attest/verify` from the script output.

### Step 4.2: Verify Attestation
In Postman:
1.  Update Collection **Variables**:
    - `clientNonce`: (Paste from script)
    - `timestamp`: (Paste from script)
    - `clientSignature`: (Paste from script)
    - `encryptionPublicKey`: (Paste the `Encryption Public Key` generated at the start of the script)
2.  Open **Client Attestation > Verify Attestation**.
3.  Click **Send**.
4.  **Result**: You should receive a `200 OK` with an encrypted `attestation` payload.

---

## 5. Audit & Transparency

These endpoints do not require complex signing and can be tested directly.

### 5.1 Latest Merkle Root
- Open **Audit & Transparency > Latest Merkle Root**.
- Click **Send**.
- Verifies that the transparency log is being correctly checkpointed.

### 5.2 Get Inclusion Proof
- Open **Audit & Transparency > Get Inclusion Proof**.
- Ensure the `logId` variable is set to a valid entry ID (e.g., `1`).
- Click **Send**.

### 5.3 Admin Audit Events
- Open **Audit & Transparency > Admin Audit Events**.
- Click **Send**.
- This shows administrative actions like server registrations.

---

## Summary of Variables
Ensure these Variables in Postman are updated correctly as you go through the steps:

| Variable | Description | Source |
| :--- | :--- | :--- |
| `baseUrl` | Server Address | Manual |
| `domain` | Server Domain | Manual |
| `serverPublicKey` | Ed25519 PubKey | `postman_helper.py` |
| `expiresAt` | Expiry Timestamp | `postman_helper.py` |
| `nonce` | Challenge Nonce | `/initiate` Response |
| `signature` | Binding Signature | `postman_helper.py` |
| `clientNonce` | Client Random Value | `postman_helper.py` |
| `timestamp` | Current Time (ms) | `postman_helper.py` |
| `clientSignature` | Attestation Sig | `postman_helper.py` |
