# VBSC Project Startup Guide

## 🏗️ Architecture Overview

This is a **Zero-Trust Communication System** with three components:

1. **Vault Authority Service** (Port 8081) - Acts as the root of trust
2. **Server-Side Relay** (Ports 8443, 9443) - Secure message relay with dual TLS endpoints
3. **Client-Side UI** (Port 8082) - Web-based chat interface

---

## 🚀 Quick Start

### Option 1: Automated Startup (Recommended)

**Linux/macOS:**
```bash
./start-all.sh
```

**Windows (PowerShell):**
```powershell
.\start-all.bat
```

This will open all three services in separate terminal tabs (Linux) or separate windows (Windows).

---

### Option 2: Manual Startup

Open **3 separate terminals** and run:

#### Terminal 1 - Vault Authority
```bash
# Linux/macOS
cd vault-authority-service && mvn spring-boot:run

# Windows (PowerShell)
cd vault-authority-service; mvn spring-boot:run
```

#### Terminal 2 - Server Relay
```bash
# Linux/macOS
cd server-side && mvn spring-boot:run

# Windows (PowerShell)
cd server-side; mvn spring-boot:run
```

#### Terminal 3 - Client UI
```bash
# Linux/macOS
cd new-client-side && mvn spring-boot:run

# Windows (PowerShell)
cd new-client-side; mvn spring-boot:run
```

---

## 🌐 Access the Application

Once all services are running:

1. Open your browser to: **http://localhost:8082**
2. You'll see the VBSC login screen
3. Enter your username (e.g., `alice@localhost`)
4. Click "Initialize" to start chatting

---

## 📍 Service Endpoints

| Service | Port | URL | Purpose |
|---------|------|-----|---------|
| Vault Authority | 8081 | http://localhost:8081 | Trust authority & policy manager |
| Server Relay (TLS 1.2) | 8443 | https://localhost:8443 | Normal sensitivity WebSocket |
| Server Relay (TLS 1.3) | 9443 | https://localhost:9443 | High sensitivity WebSocket |
| Client UI | 8082 | http://localhost:8082 | Web chat interface |

---

## ✅ Verify Services are Running

### Check Vault Authority
```bash
curl http://localhost:8081/actuator/health
```

### Check Server Relay
```bash
curl -k https://localhost:8443/api/health
```

### Check Client UI
```bash
curl http://localhost:8082/actuator/health
```

---

## 🛑 Stopping Services

Press `Ctrl+C` in each terminal window to stop the services.

---

## 🐛 Troubleshooting

### Port Already in Use
If you get a "port already in use" error:
```bash
# Find and kill the process using the port
lsof -ti:8081 | xargs kill -9  # For vault
lsof -ti:8443 | xargs kill -9  # For server
lsof -ti:8082 | xargs kill -9  # For client
```

### Service Won't Start
1. Check if Java 17+ is installed: `java -version`
2. Check if Maven is installed: `mvn -version`
3. Review logs in the terminal output

### WebSocket Connection Issues
1. Ensure all three services are running
2. Check browser console for errors (F12)
3. Verify the relay URL in client's `application.properties`

---

## 📝 Configuration Files

- **Vault**: `/home/shubham/VBSC/vault-authority-service/src/main/resources/application.properties`
- **Server**: `/home/shubham/VBSC/server-side/src/main/resources/application.yml`
- **Client**: `/home/shubham/VBSC/new-client-side/src/main/resources/application.properties`

---

## 🔒 Security Notes

This is configured for **local development** with:
- Self-signed certificates
- Mock vault mode
- Relaxed CORS policies

For production, additional security hardening is required.
