# Manual Testing Guide: Vault Server Registration

This guide explains how to manually verify the Vault Server Registration protocol using Postman.

## Overview
The registration is a two-phase protocol:
1. **Initiate**: Send metadata and get a challenge nonce.
2. **Complete**: Solve the challenge by signing `nonce + bindingHash`.

## Prerequisites
- Server must be running on `localhost:8443`.
- Python installed (for the cryptographic helper script).
- **Postman Setting**: Go to Settings -> General and toggle **SSL certificate verification** to **OFF** (since the server uses a self-signed certificate).

## Steps

### Step 1: Run the Helper Script
Open a terminal and run the registration helper script to generate the payload for the first request:
```bash
python scripts/vault_registration_helper.py
```
This will print the **Initiate Request Body**.

### Step 2: Protocol Phase 1 - Initiate
1. In Postman, create a new `POST` request to:
   `https://localhost:8443/server/register/initiate`
2. Set the `Content-Type` header to `application/json`.
3. Paste the **Initiate Request Body** from the script.
4. Send the request.
5. Copy the `nonce` from the JSON response.

### Step 3: Compute Signature
1. Go back to the terminal where the script is running.
2. Paste the `nonce` when prompted and press Enter.
3. The script will output the **Complete Request Body** (which includes the signature).

### Step 4: Protocol Phase 2 - Complete
1. In Postman, create a new `POST` request to:
   `https://localhost:8443/server/register/complete`
2. Set the `Content-Type` header to `application/json`.
3. Paste the **Complete Request Body** from the script.
4. Send the request.

---

## Expected Results

| Endpoint | Success Response | failure Response |
| :--- | :--- | :--- |
| `/initiate` | `200 OK` with `nonce` and `vaultIdentity` | `400 Bad Request` |
| `/complete` | `200 OK` with "Registration successful" | `400 Bad Request` |

## Common Issues
- **Signature Failure**: Ensure you use the exact `bindingHash` computed by the script. Even a single character difference in the `Raw binding string` (like a missing space after a comma) will cause a mismatch.
- **Nonce Expiry**: Nonces are single-use. If you need to retry `/complete`, you must get a new nonce from `/initiate`.
