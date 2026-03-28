# VBSC CLI Reference

This document describes the command-line switches available for the `start-all.bat` and `start-multi-client.bat` scripts.

## Switches

### `--clean` (or `--clean-all`)
**Effect**: Data Reset
- Wipes all local client SQLite databases (`alice_db.sqlite`, `bob_db.sqlite`).
- Resets the MySQL `vault_authority_db` transparency logs and tables.
- Clears the Relay Server's message history in `server-side/data`.
- **Use Case**: When you want to clear all chat history and start a fresh session, but keep your existing cryptographic identities.

### `--clean-full`
**Effect**: Total System Reset
- Performs everything in `--clean`.
- **Deletes the Root Signing Identity** (the CA keys).
- **Deletes the Vault Master Key** (if present and not persistent).
- **Use Case**: When the system state is corrupted, or when you want to simulate a completely new deployment with new root keys.

### `--fix-identity`
**Effect**: Identity Sync
- Resets the local cached identity of the client.
- **Use Case**: If the Vault Authority was reset (e.g., manually) but the client still tries to use an old, invalidated identity.

### `--help`
- Displays help information and exits.

---

## Shutdown Scripts

### `stop-all.bat`
**Effect**: Immediate System Shutdown
- Force-kills all processes running on VBSC ports (8081-8443, 5173-5175).
- Closes all terminal windows with titles starting with "Alice", "Bob", "Vault", or "Server Relay".
- **Use Case**: When you want to stop everything quickly without having to click through each window.

---

## Automatic Terminal Cleanup
In the `start-*.bat` scripts, when you exit the main process (Press any key), it automatically runs the same logic as `stop-all.bat` to clean up your workspace.
