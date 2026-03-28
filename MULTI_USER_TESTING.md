# Multi-User Chat Testing Guide

## Problem

When running Alice and Bob on the **same browser tabs** of `http://localhost:8082`, they share the same backend client instance and WebSocket connection. Messages appear locally but aren't actually sent through the relay server.

## Solution

Run **two separate client instances** on different ports:
- **Alice** on port **8082**
- **Bob** on port **8083**

---

## Quick Start

### Option 1: Use the Multi-Client Script

**Linux/macOS:**
```bash
./start-multi-client.sh
```

**Windows (PowerShell):**
```powershell
.\start-multi-client.bat
```

This will start:
- Vault Authority (if not running)
- Server Relay (if not running)
- Alice's client on port 8082
- Bob's client on port 8083

### Option 2: Manual Start

```bash
# Terminal 1: Alice's client (already running)
cd /home/shubham/VBSC/new-client-side
mvn spring-boot:run

# Terminal 2: Bob's client
cd /home/shubham/VBSC/new-client-side
mvn spring-boot:run -Dspring-boot.run.profiles=bob
```

---

## Testing Steps

### 1. Open Two Browser Windows

**Window 1 - Alice:**
```
http://localhost:8082
```

**Window 2 - Bob:**
```
http://localhost:8083
```

### 2. Connect Both Users

**In Alice's window (8082):**
- Username: `alice@localhost`
- Domain: `localhost`
- Click "Initialize"
- Wait for "Connected" status

**In Bob's window (8083):**
- Username: `bob@localhost`
- Domain: `localhost`
- Click "Initialize"
- Wait for "Connected" status

### 3. Send Messages

**From Alice to Bob:**
1. In Alice's window, you should see Bob in the user list (if user discovery works)
2. Click on Bob's name
3. Type a message: "Hi Bob!"
4. Press Enter or click Send

**Check Bob's window:**
- The message should appear within 2 seconds
- It will show on the left side (incoming message)

**From Bob to Alice:**
1. In Bob's window, click on Alice's name
2. Type: "Hi Alice!"
3. Send

**Check Alice's window:**
- Message should appear within 2 seconds

---

## Current Status

✅ **Alice's Client** - Running on port 8082  
✅ **Bob's Client** - Running on port 8083  
✅ **Vault Authority** - Running on port 8081  
✅ **Server Relay** - Running on ports 8443, 9443  

---

## Architecture

```
┌─────────────────────┐         ┌─────────────────────┐
│   Alice (8082)      │         │    Bob (8083)       │
│  alice@localhost    │         │  bob@localhost      │
└──────────┬──────────┘         └──────────┬──────────┘
           │                               │
           │    WebSocket Connection       │
           │                               │
           └───────────┐       ┌───────────┘
                       ↓       ↓
                ┌──────────────────┐
                │  Server Relay    │
                │  (8443/9443)     │
                └────────┬─────────┘
                         │
                         ↓
                  ┌─────────────┐
                  │    Vault    │
                  │   (8081)    │
                  └─────────────┘
```

Each client has:
- **Separate WebSocket connection** to relay
- **Separate database** (client_db.sqlite vs client_bob_db.sqlite)
- **Separate identity** (different keypairs)
- **Separate port** (8082 vs 8083)

---

## Troubleshooting

### Messages still not appearing?

**Check 1: Both clients connected?**
```bash
# Check Alice's logs
# Look for "Connected successfully!" in browser console

# Check Bob's logs
# Look for "Connected successfully!" in browser console
```

**Check 2: Server relay logs**
```bash
# In server-side terminal, look for:
# "Client authenticated and registered: clientId=alice@localhost"
# "Client authenticated and registered: clientId=bob@localhost"
```

**Check 3: User discovery**
- User list might be empty if `/api/chat/users` endpoint doesn't exist
- You can still send messages by manually selecting the user
- Check browser console for errors

**Check 4: Message polling**
- Messages update every 2 seconds
- Wait at least 2 seconds after sending
- Check browser Network tab for `/api/connection/messages` calls

### Port already in use?

```bash
# Kill existing process
lsof -ti:8083 | xargs kill -9

# Restart Bob's client
mvn spring-boot:run -Dspring-boot.run.profiles=bob
```

### Database conflicts?

Each client uses a separate database:
- Alice: `client_db.sqlite`
- Bob: `client_bob_db.sqlite`

If you see database errors, delete and restart:
```bash
cd /home/shubham/VBSC/new-client-side
rm client_bob_db.sqlite
# Restart Bob's client
```

---

## Expected Behavior

### ✅ Correct (Two Separate Clients)

```
Alice (8082) → Types "Hello" → Server Relay → Bob (8083)
Bob sees: "Hello" (incoming message, left side)

Bob (8083) → Types "Hi!" → Server Relay → Alice (8082)
Alice sees: "Hi!" (incoming message, left side)
```

### ❌ Incorrect (Same Client, Different Tabs)

```
Tab 1 (8082 as Alice) → Types "Hello" → Local storage only
Tab 2 (8082 as Bob) → Doesn't see message (different browser tab)

Both tabs share same WebSocket connection
Last connected user (Bob) overwrites Alice
Messages only stored locally, not sent through relay
```

---

## Next Steps

1. **Open both browser windows** (8082 and 8083)
2. **Connect as Alice and Bob**
3. **Try sending messages**
4. **Watch for messages to appear** (2-second delay)

If user discovery doesn't work, you can still test by:
- Manually typing the recipient username in the code
- Or waiting for the user list to populate

---

## Files Created

- `application-bob.properties` - Bob's configuration (port 8083)
- `start-multi-client.sh` - Script to start both clients
- `MULTI_USER_TESTING.md` - This guide

---

**Status:** ✅ Ready for Testing  
**Alice:** http://localhost:8082  
**Bob:** http://localhost:8083
