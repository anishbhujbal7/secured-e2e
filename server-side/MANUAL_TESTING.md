# Manual Testing Guide
This guide explains how to manually test the Zero-Trust Communication Server using both **Postman** (raw protocol) and the **Web Test Client** (E2E Cryptography).

## ⚙️ Prerequisites

1.  **Disable SSL Verification**:
    -   Go to Postman **Settings** (Gear icon).
    -   In the **General** tab, turn **OFF** `SSL certificate verification`.
    -   *Why?* The server uses self-signed certificates for local development.

---

## 📡 REST API Testing (HTTPS)

### 1. Health Check
- **Method**: `GET`
- **URL**: `https://localhost:8443/api/health`
- **Expected Result**: `200 OK`
  ```json
  {
      "status": "UP",
      "service": "zero-trust-server",
      "version": "1.0.0"
  }
  ```

### 2. Submit Vault Complaint
- **Method**: `POST`
- **URL**: `https://localhost:8443/api/vault/complaint`
- **Headers**: `Content-Type: application/json`
- **Body (raw JSON)**:
  ```json
  {
      "clientId": "test-user-1",
      "requestedTlsVersion": "TLSv1.3",
      "reason": "Policy violation detected by Vault"
  }
  ```
- **Expected Result**: `200 OK` or `201 Created`
  ```json
  {
      "status": "RECEIVED",
      "timestamp": "..."
  }
  ```

---

## 🔌 WebSocket Testing (WSS)

In Postman, click **New** -> **WebSocket**.

### 1. Basic Connection & Auth
- **URL**: `wss://localhost:8443/ws`
- **Action**: Click **Connect**.
- **Action**: Within 10 seconds, send the `AUTH` message:
  ```json
  {
      "type": "AUTH",
      "clientId": "user-A"
  }
  ```
- **Expected Result**: Receive an `ACK`:
  ```json
  {
      "type": "ACK",
      "status": "SUCCESS",
      "message": "Authentication successful"
  }
  ```

### 2. Real-time Messaging
1.  Open two Postman WebSocket tabs.
2.  **Tab 1**: Connect and Auth as `user-A`.
3.  **Tab 2**: Connect and Auth as `user-B`.
4.  From **Tab 1**, send:
    ```json
    {
        "type": "MESSAGE",
        "from": "user-A",
        "to": "user-B",
        "payload": "Hello user B!"
    }
    ```
5.  **Check Tab 2**: It should receive the message instantly.

### 3. Offline Messaging
1.  Close **Tab 2** (User B).
2.  From **Tab 1** (User A), send another message to `user-B`.
3.  Re-open **Tab 2**, Connect, and Auth as `user-B`.
4.  **Check Tab 2**: The server should immediately push the queued message.

---

## 🔒 Security Port Testing

-   **Port 8443**: Uses **TLS 1.2**. Use this for standard testing.
-   **Port 9443**: Uses **TLS 1.3**. Use this to verify compatibility with modern clients.

---

## 🔐 E2E Encryption Testing (Web Client)

Since performing X25519 and Ed25519 calculations manually in Postman is difficult, use the provided Web Test Client for E2E verification.

### 1. Setup
1.  Ensure the server is running (`mvn spring-boot:run`).
2.  Open `test/test-websocket.html` in two separate browser tabs (Tab A and Tab B).

### 2. Connection & Handshake
1.  **Tab A**: Set Client ID to `alice` and click **Connect**.
2.  **Tab B**: Set Client ID to `bob` and click **Connect**.
3.  **Tab A**: Enter `bob` in the "Recipient ID" field.
4.  **Tab A**: Click **Initiate Secure Handshake**.
5.  **Result**: Both tabs should display "✓ Handshake complete! Secure session established."

### 3. Secure Messaging
1.  **Tab A**: Type a message and click **Send Message**.
2.  **Result**: 
    - **Tab A**: Displays `[SECURE] TO bob: <plaintext>`.
    - **Tab B**: Displays `[SECURE] FROM alice: <plaintext>`.
    - **Server Logs**: Verify the server only sees the encrypted AES-GCM blob (e.g., `iv:ciphertext`).

---

## 📋 Troubleshooting
-   **Connection Refused**: Ensure the server is running.
-   **SSL Error**: Double-check that `SSL certificate verification` is OFF in Postman.
-   **Timeout**: If you get disconnected immediately, make sure you send the `AUTH` message within 10 seconds of connecting.
-   **Handshake Fails**: Ensure both clients are connected and authenticated before clicking "Initiate Secure Handshake".
