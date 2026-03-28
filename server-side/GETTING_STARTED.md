# Getting Started Guide

This guide will walk you through setting up and running the Zero-Trust Communication Server for the first time.

## 🛠️ Prerequisites

- **Java 17 or higher**: Verify with `java -version`.
- **Maven 3.6+**: Verify with `mvn -version`.
- **Ports 8443 & 9443**: Must be available on your machine.

---

## 🚀 Quick Start Steps

### 1. Generate TLS Certificates
The server requires TLS certificates to run. Use the provided PowerShell script:

```powershell
.\scripts\generate-certs.ps1
```
*This will create the necessary keystores in `src/main/resources/keystore/`.*

### 2. Build the Project
Compile the code and run unit tests to ensure everything is correct:

```bash
mvn clean package
```

### 3. Start the Server
Run the Spring Boot application using the official Maven plugin:

> [!IMPORTANT]
> Use `spring-boot` (with a hyphen). The command `springboot:run` will fail.

```bash
mvn spring-boot:run
```

### 4. Verify it's Running
Open your browser or use `curl` to check the health endpoint:

```bash
curl -k https://localhost:8443/api/health
```
**Expected Response:**
```json
{
  "status": "UP",
  "service": "zero-trust-server",
  "version": "1.0.0"
}
```

---

## 💡 Pro Tips

- **SSL Verification**: When testing with tools like Postman or Browser, you will see a "Your connection is not private" warning. This is normal for self-signed certificates. Click **Advanced** -> **Proceed to localhost**.
- **Logs**: If the server fails to start, check the logs in the `logs/` directory or the terminal output for port conflicts.
- **H2 Console**: You can view the internal database at `https://localhost:8443/h2-console`. (JDBC URL: `jdbc:h2:file:./data/messaging`, Username: `sa`, Password: empty).
