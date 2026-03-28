# Zero-Trust Server - TLS Certificate Generation Script (PowerShell)
# Generates self-signed certificates for local development
# DO NOT USE IN PRODUCTION

Write-Host "==========================================" -ForegroundColor Cyan
Write-Host "Zero-Trust Server Certificate Generator" -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan
Write-Host ""

# Configuration
$KEYSTORE_DIR = "src\main\resources\keystore"
$VALIDITY_DAYS = 365
$KEY_SIZE = 2048
$KEYSTORE_PASSWORD = "changeit"

# Create keystore directory if it doesn't exist
if (-not (Test-Path $KEYSTORE_DIR)) {
    New-Item -ItemType Directory -Path $KEYSTORE_DIR -Force | Out-Null
}

Write-Host "Step 1: Generating TLS 1.2 Certificate (Port 8443)" -ForegroundColor Yellow
Write-Host "--------------------------------------------------" -ForegroundColor Yellow

# Generate TLS 1.2 keystore
& keytool -genkeypair `
    -alias server-tls12 `
    -keyalg RSA `
    -keysize $KEY_SIZE `
    -validity $VALIDITY_DAYS `
    -keystore "$KEYSTORE_DIR\server-tls12.jks" `
    -storepass $KEYSTORE_PASSWORD `
    -keypass $KEYSTORE_PASSWORD `
    -dname "CN=localhost, OU=ZeroTrust, O=Development, L=Local, ST=Dev, C=US" `
    -ext "SAN=dns:localhost,ip:127.0.0.1" `
    -storetype JKS

Write-Host "✓ TLS 1.2 keystore created: $KEYSTORE_DIR\server-tls12.jks" -ForegroundColor Green
Write-Host ""

Write-Host "Step 2: Generating TLS 1.3 Certificate (Port 9443)" -ForegroundColor Yellow
Write-Host "--------------------------------------------------" -ForegroundColor Yellow

# Generate TLS 1.3 keystore
& keytool -genkeypair `
    -alias server-tls13 `
    -keyalg RSA `
    -keysize $KEY_SIZE `
    -validity $VALIDITY_DAYS `
    -keystore "$KEYSTORE_DIR\server-tls13.jks" `
    -storepass $KEYSTORE_PASSWORD `
    -keypass $KEYSTORE_PASSWORD `
    -dname "CN=localhost, OU=ZeroTrust, O=Development, L=Local, ST=Dev, C=US" `
    -ext "SAN=dns:localhost,ip:127.0.0.1" `
    -storetype JKS

Write-Host "✓ TLS 1.3 keystore created: $KEYSTORE_DIR\server-tls13.jks" -ForegroundColor Green
Write-Host ""

Write-Host "Step 3: Exporting Certificates (for inspection)" -ForegroundColor Yellow
Write-Host "------------------------------------------------" -ForegroundColor Yellow

# Export TLS 1.2 certificate
& keytool -exportcert `
    -alias server-tls12 `
    -keystore "$KEYSTORE_DIR\server-tls12.jks" `
    -storepass $KEYSTORE_PASSWORD `
    -file "$KEYSTORE_DIR\server-tls12.crt"

Write-Host "✓ TLS 1.2 certificate exported: $KEYSTORE_DIR\server-tls12.crt" -ForegroundColor Green

# Export TLS 1.3 certificate
& keytool -exportcert `
    -alias server-tls13 `
    -keystore "$KEYSTORE_DIR\server-tls13.jks" `
    -storepass $KEYSTORE_PASSWORD `
    -file "$KEYSTORE_DIR\server-tls13.crt"

Write-Host "✓ TLS 1.3 certificate exported: $KEYSTORE_DIR\server-tls13.crt" -ForegroundColor Green
Write-Host ""

Write-Host "Step 4: Displaying Certificate Information" -ForegroundColor Yellow
Write-Host "-------------------------------------------" -ForegroundColor Yellow

Write-Host ""
Write-Host "TLS 1.2 Certificate Details:" -ForegroundColor Cyan
& keytool -list -v `
    -alias server-tls12 `
    -keystore "$KEYSTORE_DIR\server-tls12.jks" `
    -storepass $KEYSTORE_PASSWORD | Select-String -Pattern "Owner:" -Context 0,5

Write-Host ""
Write-Host "TLS 1.3 Certificate Details:" -ForegroundColor Cyan
& keytool -list -v `
    -alias server-tls13 `
    -keystore "$KEYSTORE_DIR\server-tls13.jks" `
    -storepass $KEYSTORE_PASSWORD | Select-String -Pattern "Owner:" -Context 0,5

Write-Host ""
Write-Host "==========================================" -ForegroundColor Cyan
Write-Host "Certificate Generation Complete!" -ForegroundColor Cyan
Write-Host "==========================================" -ForegroundColor Cyan
Write-Host ""
Write-Host "Generated files:" -ForegroundColor Green
Write-Host "  - $KEYSTORE_DIR\server-tls12.jks (TLS 1.2 keystore)"
Write-Host "  - $KEYSTORE_DIR\server-tls13.jks (TLS 1.3 keystore)"
Write-Host "  - $KEYSTORE_DIR\server-tls12.crt (TLS 1.2 certificate)"
Write-Host "  - $KEYSTORE_DIR\server-tls13.crt (TLS 1.3 certificate)"
Write-Host ""
Write-Host "⚠️  WARNING: These are self-signed certificates for development only!" -ForegroundColor Red
Write-Host "    Do NOT use in production environments." -ForegroundColor Red
Write-Host ""
