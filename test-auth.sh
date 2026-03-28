#!/bin/bash

echo "=== Testing VBSC Authentication System ==="
echo ""

# Test 1: Register a new user (Alice)
echo "1. Registering user 'alice'..."
REGISTER_RESPONSE=$(curl -s -X POST http://localhost:8082/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"test123","domain":"localhost"}')

echo "Response: $REGISTER_RESPONSE"
echo ""

# Extract identity ID
IDENTITY_ID=$(echo $REGISTER_RESPONSE | grep -o '"identityId":"[^"]*"' | cut -d'"' -f4)
echo "Alice's Identity ID: $IDENTITY_ID"
echo ""

# Test 2: Try to register same user again (should fail)
echo "2. Attempting to register 'alice' again (should fail)..."
curl -s -X POST http://localhost:8082/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"test123","domain":"localhost"}'
echo ""
echo ""

# Test 3: Login with correct credentials
echo "3. Logging in as 'alice' with correct password..."
curl -s -X POST http://localhost:8082/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"test123","domain":"localhost"}'
echo ""
echo ""

# Test 4: Login with wrong password
echo "4. Logging in as 'alice' with wrong password (should fail)..."
curl -s -X POST http://localhost:8082/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","password":"wrongpass","domain":"localhost"}'
echo ""
echo ""

# Test 5: Register Bob
echo "5. Registering user 'bob'..."
curl -s -X POST http://localhost:8082/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"bob","password":"test456","domain":"localhost","email":"bob@example.com"}'
echo ""
echo ""

echo "=== Test Complete ==="
