#!/bin/bash

echo "🚀 Starting VBSC with Multiple Clients..."
echo ""

# Colors
GREEN='\033[0;32m'
BLUE='\033[0;34m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

# Handle Vault Master Key Persistence
VAULT_KEY_FILE="/home/shubham/VBSC/.vault_master_key"
if [ ! -f "$VAULT_KEY_FILE" ]; then
    echo -e "${BLUE}Generating persistent Vault Master Key...${NC}"
    # Random 32-character string
    head /dev/urandom | tr -dc A-Za-z0-9 | head -c 32 > "$VAULT_KEY_FILE"
    chmod 600 "$VAULT_KEY_FILE"
fi
export VAULT_MASTER_KEY=$(cat "$VAULT_KEY_FILE")
echo -e "${GREEN}✓${NC} Persistent Vault Master Key loaded"

# Parse arguments
CLEAN_CLIENTS=false
CLEAN_VAULT_DB=false
CLEAN_VAULT_IDENTITY=false
CLEAN_ROOT_IDENTITY=false

if [[ "$1" == "--clean" || "$1" == "--clean-all" ]]; then
    CLEAN_CLIENTS=true
    CLEAN_VAULT_DB=true
    CLEAN_VAULT_IDENTITY=true
    echo -e "${YELLOW}⚠️  Standard cleanup enabled (Root Identity Preserved)${NC}"
    echo ""
elif [[ "$1" == "--clean-full" ]]; then
    CLEAN_CLIENTS=true
    CLEAN_VAULT_DB=true
    CLEAN_VAULT_IDENTITY=true
    CLEAN_ROOT_IDENTITY=true
    echo -e "${RED}⚠️  FULL NUCLEAR RESET: Deleting Root Identity & All Logs${NC}"
    echo ""
elif [[ "$1" == "--fix-identity" ]]; then
    CLEAN_VAULT_IDENTITY=true
    echo -e "${YELLOW}⚠️  Repairing Encryption Identity (Root Signing Key preserved)${NC}"
    echo ""
fi

# Clean Client databases
if [ "$CLEAN_CLIENTS" = true ]; then
    echo -e "${BLUE}Cleaning client SQLite databases...${NC}"
    cd /home/shubham/VBSC/new-client-side
    rm -f alice_db.sqlite bob_db.sqlite client_db.sqlite client_bob_db.sqlite client_db_b.sqlite
    echo -e "${GREEN}✓${NC} All client SQLite databases removed"
    echo ""
fi

# Reset Root Identity (Nuclear option)
if [ "$CLEAN_ROOT_IDENTITY" = true ]; then
    echo -e "${RED}Deleting Root Signing Identity...${NC}"
    rm -f /home/shubham/VBSC/vault-authority-service/vault.signing.bin
    echo -e "${GREEN}✓${NC} Root signing key removed (all old Merkle links will break!)"
    echo ""
fi

# Reset Encryption Identity (Fixes 'Tag Mismatch' / Rotation)
if [ "$CLEAN_VAULT_IDENTITY" = true ]; then
    echo -e "${BLUE}Cycling Encryption Identity...${NC}"
    rm -f /home/shubham/VBSC/vault-authority-service/vault.identity
    echo -e "${GREEN}✓${NC} Encryption identity file removed (session keys rotated)"
    echo ""
fi

# Reset Vault Database (Logs)
if [ "$CLEAN_VAULT_DB" = true ]; then
    echo -e "${BLUE}Resetting MySQL Transparency Logs...${NC}"
    mysql -u root -p2005 -e "DROP DATABASE IF EXISTS vault_authority_db; CREATE DATABASE vault_authority_db;" 2>/dev/null
    echo -e "${GREEN}✓${NC} MySQL database reset"
    echo ""
fi

# Check if services are already running
if lsof -Pi :8081 -sTCP:LISTEN -t >/dev/null 2>&1; then
    echo -e "${GREEN}✓${NC} Vault Authority already running on port 8081"
else
    echo -e "${BLUE}Starting Vault Authority (Port 8081)...${NC}"
    cd /home/shubham/VBSC/vault-authority-service
    gnome-terminal --tab --title="Vault Authority" -- bash -c "mvn spring-boot:run; exec bash" &
    sleep 5
fi

# Vault Dashboard on port 5175
if lsof -Pi :5175 -sTCP:LISTEN -t >/dev/null 2>&1; then
    echo -e "${GREEN}✓${NC} Vault Dashboard already running on port 5175"
else
    echo -e "${BLUE}Starting Vault Dashboard (Port 5175)...${NC}"
    cd /home/shubham/VBSC/vault-authority-service/vault-dashboard
    gnome-terminal --tab --title="Vault Dashboard" -- bash -c "npm run dev -- --port 5175; exec bash" &
    sleep 3
fi

if lsof -Pi :8443 -sTCP:LISTEN -t >/dev/null 2>&1; then
    echo -e "${GREEN}✓${NC} Server Relay already running on ports 8443/9443"
else
    echo -e "${BLUE}Starting Server Relay (Ports 8443, 9443)...${NC}"
    cd /home/shubham/VBSC/server-side
    gnome-terminal --tab --title="Server Relay" -- bash -c "mvn spring-boot:run; exec bash" &
    sleep 3
fi

echo ""
echo -e "${YELLOW}Starting Client Instances...${NC}"
echo ""

# Alice's Backend on port 8082
if lsof -Pi :8082 -sTCP:LISTEN -t >/dev/null 2>&1; then
    echo -e "${GREEN}✓${NC} Alice's backend already running on port 8082"
else
    echo -e "${BLUE}Starting Alice's Backend (Port 8082)...${NC}"
    cd /home/shubham/VBSC/new-client-side
    gnome-terminal --tab --title="Backend - Alice (8082)" -- bash -c "SERVER_PORT=8082 SPRING_DATASOURCE_URL=jdbc:sqlite:alice_db.sqlite CLIENT_ID=client-alice mvn spring-boot:run; exec bash" &
    sleep 3
fi

# Alice's Frontend on port 5173
if lsof -Pi :5173 -sTCP:LISTEN -t >/dev/null 2>&1; then
    echo -e "${GREEN}✓${NC} Alice's frontend already running on port 5173"
else
    echo -e "${BLUE}Starting Alice's Frontend (Port 5173)...${NC}"
    cd /home/shubham/VBSC/new-client-side/frontend
    gnome-terminal --tab --title="Frontend - Alice (5173)" -- bash -c "VITE_PROXY_TARGET=http://localhost:8082 npm run dev; exec bash" &
    sleep 2
fi

# Bob's Backend on port 8083
if lsof -Pi :8083 -sTCP:LISTEN -t >/dev/null 2>&1; then
    echo -e "${GREEN}✓${NC} Bob's backend already running on port 8083"
else
    echo -e "${BLUE}Starting Bob's Backend (Port 8083)...${NC}"
    cd /home/shubham/VBSC/new-client-side
    gnome-terminal --tab --title="Backend - Bob (8083)" -- bash -c "SERVER_PORT=8083 SPRING_DATASOURCE_URL=jdbc:sqlite:bob_db.sqlite CLIENT_ID=client-bob mvn spring-boot:run; exec bash" &
    sleep 3
fi

# Bob's Frontend on port 5174
if lsof -Pi :5174 -sTCP:LISTEN -t >/dev/null 2>&1; then
    echo -e "${GREEN}✓${NC} Bob's frontend already running on port 5174"
else
    echo -e "${BLUE}Starting Bob's Frontend (Port 5174)...${NC}"
    cd /home/shubham/VBSC/new-client-side/frontend
    gnome-terminal --tab --title="Frontend - Bob (5174)" -- bash -c "VITE_PROXY_TARGET=http://localhost:8083 PORT=5174 npm run dev -- --port 5174; exec bash" &
    sleep 2
fi

echo ""
echo -e "${GREEN}✅ All services started!${NC}"
echo ""
echo "📍 Access Points:"
echo "   ${BLUE}Alice:${NC}"
echo "      - Frontend: http://localhost:5173"
echo "      - Backend:  http://localhost:8082"
echo ""
echo "   ${BLUE}Bob:${NC}"
echo "      - Frontend: http://localhost:5174"
echo "      - Backend:  http://localhost:8083"
echo ""
echo "   ${BLUE}Infrastructure:${NC}"
echo "      - Vault API:       http://localhost:8081"
echo "      - Vault Dashboard: http://localhost:5175"
echo "      - Server Relay:    https://localhost:8443 / https://localhost:9443"
echo ""
echo -e "${YELLOW}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo -e "${YELLOW}📝 Testing Instructions (New Authentication Flow)${NC}"
echo -e "${YELLOW}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo ""
echo -e "${GREEN}Step 1: Register Users${NC}"
echo "   1. Open http://localhost:5173/signup (Alice's window)"
echo "      → Username: alice"
echo "      → Password: test123"
echo "      → Domain: localhost"
echo "      → Click 'Request Attestation'"
echo "      → Note the auto-generated Identity ID"
echo ""
echo "   2. Open http://localhost:5174/signup (Bob's window, incognito)"
echo "      → Username: bob"
echo "      → Password: test456"
echo "      → Domain: localhost"
echo "      → Click 'Request Attestation'"
echo ""
echo -e "${GREEN}Step 2: Login${NC}"
echo "   1. Alice: http://localhost:5173/login"
echo "      → Username: alice"
echo "      → Password: test123"
echo "      → Domain: localhost"
echo "      → Select security mode"
echo ""
echo "   2. Bob: http://localhost:5174/login"
echo "      → Username: bob"
echo "      → Password: test456"
echo "      → Domain: localhost"
echo "      → Select security mode"
echo ""
echo -e "${GREEN}Step 3: Send Messages${NC}"
echo "   1. In Alice's window: Click on 'bob' in user list"
echo "   2. Type message and press Enter"
echo "   3. Message should appear in both windows!"
echo ""
echo -e "${YELLOW}💡 Tips:${NC}"
echo "   • Roots of Trust: Signing keys are now permanent in 'vault.signing.bin'"
echo "   • --fix-identity: Fix crashes by rotating encryption keys ONLY"
echo "   • --clean-all   : Reset DBs but KEEP root signing identity"
echo "   • --clean-full  : Nuclear reset (wipes root identity & all data)"
echo "   • Vault Dashboard (5175) shows real-time Merkle logs"
echo "   • Check terminals for any errors"
echo "   • Frontend hot-reloads on code changes"
echo ""

