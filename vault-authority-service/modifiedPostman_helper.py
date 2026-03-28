import base64
import time
import json
import hashlib
from cryptography.hazmat.primitives.asymmetric import ed25519, x25519
from cryptography.hazmat.primitives import serialization


# ================== UTILITIES ==================

def b64(data: bytes) -> str:
    return base64.b64encode(data).decode("utf-8")


def sign_ed25519(priv: ed25519.Ed25519PrivateKey, msg: str) -> str:
    return b64(priv.sign(msg.encode("utf-8")))


def java_list_to_string(lst):
    # EXACT Java ArrayList.toString()
    if lst is None or len(lst) == 0:
        return "[]"
    return "[" + ", ".join(lst) + "]"


def calculate_binding_hash(
    domain,
    signing_pub_b64,
    encryption_pub_b64,
    policy,
    expires_at,
    tls,
    ciphers
):
    tls_str = java_list_to_string(sorted(tls))
    cipher_str = java_list_to_string(sorted(ciphers))

    raw = (
        f"{domain}|{signing_pub_b64}|{encryption_pub_b64}|"
        f"{policy}|{expires_at}|{tls_str}|{cipher_str}"
    )

    return b64(hashlib.sha256(raw.encode("utf-8")).digest())


# ================== MAIN ==================

def main():
    print("\n=== VAULT POSTMAN HELPER (WITH CLIENT PRIVATE KEY) ===\n")

    # -------- Generate Signing Key (Ed25519) --------
    signing_priv = ed25519.Ed25519PrivateKey.generate()
    signing_pub_b64 = b64(
        signing_priv.public_key().public_bytes(
            serialization.Encoding.Raw,
            serialization.PublicFormat.Raw
        )
    )

    # -------- Generate Encryption Key (X25519) --------
    encryption_priv = x25519.X25519PrivateKey.generate()
    encryption_pub_b64 = b64(
        encryption_priv.public_key().public_bytes(
            serialization.Encoding.Raw,
            serialization.PublicFormat.Raw
        )
    )

    # ⚠️ FOR TESTING ONLY — SAVE THIS TO DECRYPT ATTESTATION
    client_enc_private_b64 = b64(
        encryption_priv.private_bytes(
            encoding=serialization.Encoding.Raw,
            format=serialization.PrivateFormat.Raw,
            encryption_algorithm=serialization.NoEncryption()
        )
    )

    print("CLIENT_SIGNING_PUBLIC_KEY_BASE64:")
    print(signing_pub_b64)

    print("\nCLIENT_ENCRYPTION_PUBLIC_KEY_BASE64:")
    print(encryption_pub_b64)

    print("\nCLIENT_X25519_PRIVATE_KEY_BASE64 (SAVE THIS FOR DECRYPTION):")
    print(client_enc_private_b64)

    # -------- Server Registration --------
    domain = input("\nEnter server domain (e.g. pqr.com): ").strip()
    policy = "null"
    expires_at = int(time.time() * 1000) + (365 * 24 * 3600 * 1000)

    tls_versions = ["TLSv1.3"]
    cipher_suites = ["TLS_AES_256_GCM_SHA384"]

    binding_hash = calculate_binding_hash(
        domain,
        signing_pub_b64,
        encryption_pub_b64,
        policy,
        expires_at,
        tls_versions,
        cipher_suites
    )

    # -------- INITIATE --------
    print("\n===== POST /server/register/initiate =====\n")
    print(json.dumps({
        "domain": domain,
        "serverSigningPublicKey": signing_pub_b64,
        "serverEncryptionPublicKey": encryption_pub_b64,
        "policy": policy,
        "expiresAt": expires_at,
        "supportedTlsVersions": tls_versions,
        "supportedCipherSuites": cipher_suites
    }, indent=2))

    nonce = input("\nPaste nonce from /initiate response: ").strip()

    # -------- COMPLETE --------
    signature = sign_ed25519(signing_priv, nonce + binding_hash)

    print("\n===== POST /server/register/complete =====\n")
    print(json.dumps({
        "nonce": nonce,
        "domain": domain,
        "serverSigningPublicKey": signing_pub_b64,
        "serverEncryptionPublicKey": encryption_pub_b64,
        "signature": signature,
        "policy": policy,
        "expiresAt": expires_at,
        "supportedTlsVersions": tls_versions,
        "supportedCipherSuites": cipher_suites
    }, indent=2))

    print("\n=== SERVER REGISTRATION DONE ===\n")

    # -------- CLIENT ATTESTATION --------
    print("\n===== POST /client/attest/verify =====\n")

    client_nonce = b64(hashlib.sha256(str(time.time()).encode()).digest()[:16])
    timestamp = int(time.time() * 1000)

    tls_client = []
    cipher_client = []
    dns_pref = False

    # EXACT Java message reconstruction
    message = (
        client_nonce
        + domain
        + signing_pub_b64
        + encryption_pub_b64
        + str(timestamp)
        + java_list_to_string(tls_client)
        + java_list_to_string(cipher_client)
        + ("true" if dns_pref else "false")
    )

    client_signature = sign_ed25519(signing_priv, message)

    print(json.dumps({
        "clientNonce": client_nonce,
        "targetDomain": domain,
        "clientSigningPublicKey": signing_pub_b64,
        "clientEncryptionPublicKey": encryption_pub_b64,
        "timestamp": timestamp,
        "signature": client_signature,
        "tlsVersions": tls_client,
        "cipherSuites": cipher_client,
        "dnsPreference": dns_pref
    }, indent=2))

    print("\n=== ALL PAYLOADS READY ===\n")
    print("⚠️ Save the CLIENT_X25519_PRIVATE_KEY_BASE64 above to decrypt attestation.")


if __name__ == "__main__":
    main()
