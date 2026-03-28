import hashlib
import base64
import json
from cryptography.hazmat.primitives.asymmetric import ed25519

def calculate_binding_hash(domain, signing_pub_key, encryption_pub_key, policy, expires_at, tls_versions, cipher_suites):
    # Sort lists
    tls_versions.sort()
    cipher_suites.sort()
    
    # Format lists as Java ArrayList.toString()
    # e.g., ["TLSv1.3"] -> ["TLSv1.3"] (brackets and space after comma)
    tls_str = "[" + ", ".join(tls_versions) + "]"
    cipher_str = "[" + ", ".join(cipher_suites) + "]"
    
    # Construct raw string
    raw = f"{domain}|{signing_pub_key}|{encryption_pub_key}|{policy}|{expires_at}|{tls_str}|{cipher_str}"
    print(f"DEBUG: Raw binding string: {raw}")
    
    # SHA-256
    hash_bytes = hashlib.sha256(raw.encode('utf-8')).digest()
    return base64.b64encode(hash_bytes).decode('utf-8')

def sign_message(private_key, nonce, binding_hash):
    message = f"{nonce}{binding_hash}".encode('utf-8')
    signature = private_key.sign(message)
    return base64.b64encode(signature).decode('utf-8')

def main():
    # 1. Generate or use existing keys
    # For testing, we generate a new one
    priv_key = ed25519.Ed25519PrivateKey.generate()
    pub_key = priv_key.public_key()
    
    signing_pub_key = base64.b64encode(pub_key.public_bytes_raw()).decode('utf-8')
    encryption_pub_key = base64.b64encode(b'\x00' * 32).decode('utf-8') # Mock X25519
    
    domain = "pqr.com"
    policy = "null"
    expires_at = 1771111111000
    tls_versions = ["TLSv1.3"]
    cipher_suites = ["TLS_AES_256_GCM_SHA384"]
    
    print("--- STEP 1: INITIAL REQUEST DATA ---")
    initiate_request = {
        "domain": domain,
        "serverSigningPublicKey": signing_pub_key,
        "serverEncryptionPublicKey": encryption_pub_key,
        "policy": policy,
        "expiresAt": expires_at,
        "supportedTlsVersions": tls_versions,
        "supportedCipherSuites": cipher_suites
    }
    print(json.dumps(initiate_request, indent=2))
    print("\nUse this as the body for POST https://localhost:8443/server/register/initiate")
    
    print("\n--- STEP 2: COMPLETE AFTER GETTING NONCE ---")
    nonce = input("Enter nonce from /initiate response: ").strip()
    
    binding_hash = calculate_binding_hash(domain, signing_pub_key, encryption_pub_key, policy, expires_at, tls_versions, cipher_suites)
    print(f"Computed Binding Hash: {binding_hash}")
    
    signature = sign_message(priv_key, nonce, binding_hash)
    print(f"Generated Signature: {signature}")
    
    complete_request = initiate_request.copy()
    complete_request["nonce"] = nonce
    complete_request["signature"] = signature
    
    print("\n--- FINAL REQUEST BODY ---")
    print(json.dumps(complete_request, indent=2))
    print("\nUse this as the body for POST https://localhost:8443/server/register/complete")

if __name__ == "__main__":
    main()
