#!/bin/bash

# Zero-Trust Server - TLS Certificate Generation Script
# Generates self-signed certificates for local development
# DO NOT USE IN PRODUCTION

set -e

echo "=========================================="
echo "Zero-Trust Server Certificate Generator"
echo "=========================================="
echo ""

# Configuration
KEYSTORE_DIR="src/main/resources/keystore"
VALIDITY_DAYS=365
KEY_SIZE=2048
KEYSTORE_PASSWORD="changeit"

# Create keystore directory if it doesn't exist
mkdir -p "$KEYSTORE_DIR"

echo "Step 1: Generating TLS 1.2 Certificate (Port 8443)"
echo "--------------------------------------------------"

# Generate TLS 1.2 keystore
keytool -genkeypair \
    -alias server-tls12 \
    -keyalg RSA \
    -keysize $KEY_SIZE \
    -validity $VALIDITY_DAYS \
    -keystore "$KEYSTORE_DIR/server-tls12.jks" \
    -storepass $KEYSTORE_PASSWORD \
    -keypass $KEYSTORE_PASSWORD \
    -dname "CN=localhost, OU=ZeroTrust, O=Development, L=Local, ST=Dev, C=US" \
    -ext "SAN=dns:localhost,ip:127.0.0.1" \
    -storetype JKS

echo "✓ TLS 1.2 keystore created: $KEYSTORE_DIR/server-tls12.jks"
echo ""

echo "Step 2: Generating TLS 1.3 Certificate (Port 9443)"
echo "--------------------------------------------------"

# Generate TLS 1.3 keystore
keytool -genkeypair \
    -alias server-tls13 \
    -keyalg RSA \
    -keysize $KEY_SIZE \
    -validity $VALIDITY_DAYS \
    -keystore "$KEYSTORE_DIR/server-tls13.jks" \
    -storepass $KEYSTORE_PASSWORD \
    -keypass $KEYSTORE_PASSWORD \
    -dname "CN=localhost, OU=ZeroTrust, O=Development, L=Local, ST=Dev, C=US" \
    -ext "SAN=dns:localhost,ip:127.0.0.1" \
    -storetype JKS

echo "✓ TLS 1.3 keystore created: $KEYSTORE_DIR/server-tls13.jks"
echo ""

echo "Step 3: Exporting Certificates (for inspection)"
echo "------------------------------------------------"

# Export TLS 1.2 certificate
keytool -exportcert \
    -alias server-tls12 \
    -keystore "$KEYSTORE_DIR/server-tls12.jks" \
    -storepass $KEYSTORE_PASSWORD \
    -file "$KEYSTORE_DIR/server-tls12.crt"

echo "✓ TLS 1.2 certificate exported: $KEYSTORE_DIR/server-tls12.crt"

# Export TLS 1.3 certificate
keytool -exportcert \
    -alias server-tls13 \
    -keystore "$KEYSTORE_DIR/server-tls13.jks" \
    -storepass $KEYSTORE_PASSWORD \
    -file "$KEYSTORE_DIR/server-tls13.crt"

echo "✓ TLS 1.3 certificate exported: $KEYSTORE_DIR/server-tls13.crt"
echo ""

echo "Step 4: Displaying Certificate Information"
echo "-------------------------------------------"

echo ""
echo "TLS 1.2 Certificate Details:"
keytool -list -v \
    -alias server-tls12 \
    -keystore "$KEYSTORE_DIR/server-tls12.jks" \
    -storepass $KEYSTORE_PASSWORD | grep -A 5 "Owner:"

echo ""
echo "TLS 1.3 Certificate Details:"
keytool -list -v \
    -alias server-tls13 \
    -keystore "$KEYSTORE_DIR/server-tls13.jks" \
    -storepass $KEYSTORE_PASSWORD | grep -A 5 "Owner:"

echo ""
echo "=========================================="
echo "Certificate Generation Complete!"
echo "=========================================="
echo ""
echo "Generated files:"
echo "  - $KEYSTORE_DIR/server-tls12.jks (TLS 1.2 keystore)"
echo "  - $KEYSTORE_DIR/server-tls13.jks (TLS 1.3 keystore)"
echo "  - $KEYSTORE_DIR/server-tls12.crt (TLS 1.2 certificate)"
echo "  - $KEYSTORE_DIR/server-tls13.crt (TLS 1.3 certificate)"
echo ""
echo "⚠️  WARNING: These are self-signed certificates for development only!"
echo "    Do NOT use in production environments."
echo ""
