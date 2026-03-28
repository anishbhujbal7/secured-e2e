# Zero-Trust Communication Server

A secure, vault-based messaging relay server built with Spring Boot, supporting dual TLS endpoints and WebSocket-based real-time communication.

## 🏗️ Architecture Overview

This server implements a **zero-trust security model** where:
- **Vault** acts as the trust authority and policy manager
- **Server** declares capabilities and relays encrypted messages
- **Clients** enforce security policies based on Vault bindings

The server exposes two fixed TLS endpoints:
- **Port 8443**: TLS 1.2 for normal/low sensitivity data
- **Port 9443**: TLS 1.3 for sensitive data

## 🔐 Security Model

### Zero-Trust Principles

1. **Server Never Acts as Trust Authority**: The server declares its TLS capabilities (versions, cipher suites, SPKI pins) but does NOT validate certificates or establish trust.

2. **Vault Manages Trust**: Vault issues signed bindings that clients use to verify server capabilities.

3. **Clients Enforce Policies**: Clients decide whether to connect based on their security requirements and Vault bindings.

4. **Server Relays Data**: The server relays end-to-end encrypted messages without decryption.

5. **No Runtime TLS Reconfiguration**: TLS version is fixed per port and cannot be changed at runtime. Vault complaints are logged for manual review.

## 📋 Prerequisites

- **Java 17+** (JDK)
- **Maven 3.6+**
- **Ports 8443 and 9443** available

## 🚀 Quick Start

### 1. Generate TLS Certificates

**Windows (PowerShell):**
```powershell
.\scripts\generate-certs.ps1
```

**Linux/Mac (Bash):**
```bash
chmod +x scripts/generate-certs.sh
./scripts/generate-certs.sh
```

This generates self-signed certificates for local development.

### 2. Build the Project

```bash
mvn clean package
```

### 3. Run the Server

```bash
mvn spring-boot:run
```

Or run the JAR directly:
```bash
java -jar target/server-1.0.0.jar
```

### 4. Verify Server is Running

**Health Check:**
```bash
curl -k https://localhost:8443/api/health
```

**Expected Response:**
```json
{
  "status": "UP",
  "service": "zero-trust-server",
  "version": "1.0.0",
  "timestamp": "2026-01-20T16:28:44.123Z"
}
```

## 🔌 WebSocket Connection

### Connection Flow

1. **Connect** to `wss://localhost:8443/ws` or `wss://localhost:9443/ws`
2. **Send AUTH message** within 10 seconds:
   ```json
   {
     "type": "AUTH",
     "clientId": "user123"
   }
   ```
3. **Receive ACK**:
   ```json
   {
     "type": "ACK",
     "status": "SUCCESS",
     "message": "Authentication successful"
   }
   ```
4. **Send/Receive Messages**:
   ```json
   {
     "type": "MESSAGE",
     "from": "user123",
     "to": "user456",
     "payload": "encrypted message content"
   }
   ```

### Authentication Timeout

If AUTH message is not received within **10 seconds**, the connection is closed automatically.

## 📡 API Endpoints

### Health & Monitoring

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/health` | GET | Basic health check |
| `/api/health/tls` | GET | TLS endpoint status |
| `/api/health/sessions` | GET | Active WebSocket sessions |
| `/api/health/vault` | GET | Vault registration status |

### Vault Integration

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/vault/complaint` | POST | Receive policy complaints from Vault |
| `/vault/register` | POST | MockVault registration endpoint (dev only) |
| `/vault/complaint` | POST | MockVault complaint endpoint (dev only) |

## 🗄️ Database

The server uses **H2** embedded database with file persistence.

**Database Location:** `./data/messaging.mv.db`

**H2 Console (Development Only):**
- URL: `https://localhost:8443/h2-console`
- JDBC URL: `jdbc:h2:file:./data/messaging`
- Username: `sa`
- Password: _(empty)_

### Database Schema

**clients** - Client connection status
- `client_id` (unique)
- `connected` (boolean)
- `last_seen` (timestamp)

**messages** - Offline message queue
- `sender`, `receiver`
- `payload` (encrypted)
- `delivered` (boolean)
- `timestamp`

**vault_complaints** - Policy violation complaints
- `client_id`
- `requested_tls_version`
- `requested_ciphers`
- `notes`
- `timestamp`

## 🔧 Configuration

Key configuration in `application.yml`:

```yaml
app:
  server:
    domain: localhost
  
  tls:
    endpoints:
      - port: 8443
        version: TLSv1.2
      - port: 9443
        version: TLSv1.3
  
  vault:
    url: http://localhost:8200
    mock-mode: true  # Use MockVault for development
  
  websocket:
    auth-timeout-seconds: 10
```

## 🧪 Testing

### Test WebSocket Connection

A simple HTML test client is provided:

```bash
# Open in browser
start test/test-websocket.html
```

Or use `wscat`:
```bash
npm install -g wscat
wscat -c wss://localhost:8443/ws --no-check
```

Then send:
```json
{"type":"AUTH","clientId":"testuser"}
```

### Integration Tests

Run integration tests:
```bash
mvn test
```

## 📊 Monitoring & Logs

### Log Files

Logs are written to the `logs/` directory:

- `server.log` - General application logs
- `audit.log` - Security and audit events (logins, message routing, etc.)

### Audit Trail

All security-relevant events are logged with `[AUDIT]` prefix:
- Client connections/disconnections
- Authentication attempts
- Message routing
- Vault complaints
- Security violations

## 🔒 Security Considerations

### Development vs Production

⚠️ **This configuration is for LOCAL DEVELOPMENT ONLY**

For production deployment:

1. **Replace self-signed certificates** with certificates from a trusted CA
2. **Disable H2 console** (`spring.h2.console.enabled=false`)
3. **Restrict CORS origins** (`app.websocket.allowed-origins`)
4. **Use actual Vault** instead of MockVault
5. **Enable authentication** for REST endpoints
6. **Use HTTPS for Vault communication**
7. **Implement rate limiting**
8. **Add input sanitization**

### TLS Configuration

- TLS version is **fixed per port** and cannot be changed at runtime
- Cipher suites are **pre-configured** per endpoint
- No dynamic TLS negotiation
- Vault complaints are **logged only**, not acted upon automatically

## 🐛 Troubleshooting

### Port Already in Use

If ports 8443 or 9443 are already in use:
1. Stop the conflicting process
2. Or change ports in `application.yml`

### Certificate Errors

If you see certificate errors:
1. Regenerate certificates: `.\scripts\generate-certs.ps1`
2. Ensure keystores are in `src/main/resources/keystore/`
3. Check keystore password matches `application.yml`

### WebSocket Connection Fails

1. Verify server is running: `curl -k https://localhost:8443/api/health`
2. Check firewall allows ports 8443 and 9443
3. Ensure AUTH message is sent within 10 seconds
4. Check browser console for errors

### Vault Registration Fails

In development mode with MockVault:
1. Ensure `app.vault.mock-mode=true`
2. Check logs for registration errors
3. Verify certificates were generated successfully

## 📁 Project Structure

```
server-side/
├── src/main/java/com/zerotrust/server/
│   ├── config/          # TLS, WebSocket configuration
│   ├── controller/      # REST endpoints
│   ├── exception/       # Exception handling
│   ├── mock/            # MockVault (dev only)
│   ├── model/           # Entities and DTOs
│   ├── repository/      # JPA repositories
│   ├── service/         # Business logic
│   ├── util/            # Utilities (SPKI pin calculation)
│   ├── websocket/       # WebSocket handler
│   └── ServerApplication.java
├── src/main/resources/
│   ├── keystore/        # TLS certificates
│   ├── application.yml  # Configuration
│   └── logback-spring.xml
├── scripts/
│   ├── generate-certs.ps1
│   └── generate-certs.sh
└── pom.xml
```

## 🤝 Contributing

This is a reference implementation for educational purposes. For production use, additional security hardening is required.

## 📄 License

This project is provided as-is for educational and development purposes.

## 🆘 Support

For issues or questions:
1. Check the troubleshooting section
2. Review logs in `logs/` directory
3. Verify configuration in `application.yml`
4. Check H2 console for database state

---

**Remember:** This server implements a zero-trust model where:
- **Vault decides trust**
- **Clients enforce policy**
- **Server only declares capabilities and relays data**
