#!/bin/bash

echo "🚀 Starting VBSC Zero-Trust Communication System..."
echo ""

# Colors for output
GREEN='\033[0;32m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Function to start a service in a new terminal
start_service() {
    local service_name=$1
    local service_dir=$2
    local port=$3
    
    echo -e "${BLUE}Starting $service_name on port $port...${NC}"
    cd "$service_dir"
    gnome-terminal --tab --title="$service_name" -- bash -c "mvn spring-boot:run; exec bash" &
    sleep 2
}

# Start services in order
echo "1️⃣  Starting Vault Authority Service (Port 8081)..."
start_service "Vault Authority" "/home/shubham/VBSC/vault-authority-service" "8081"

echo "2️⃣  Starting Server-Side Relay (Ports 8443, 9443)..."
start_service "Server Relay" "/home/shubham/VBSC/server-side" "8443/9443"

echo "3️⃣  Starting Client-Side UI (Port 8082)..."
start_service "Client UI" "/home/shubham/VBSC/new-client-side" "8082"

echo ""
echo -e "${GREEN}✅ All services are starting!${NC}"
echo ""
echo "📍 Access Points:"
echo "   - Vault Authority: http://localhost:8081"
echo "   - Server Relay (TLS 1.2): https://localhost:8443"
echo "   - Server Relay (TLS 1.3): https://localhost:9443"
echo "   - Client UI: http://localhost:8082"
echo ""
echo "🌐 Open your browser to: http://localhost:8082"
echo ""
