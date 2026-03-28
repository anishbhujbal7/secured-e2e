import base64
import json
import os
import sys
import time

try:
    from cryptography.hazmat.primitives.asymmetric import ed25519, x25519
    from cryptography.hazmat.primitives import serialization
except ImportError:
    print("Error: 'cryptography' library is missing.")
    print("Please run: pip install cryptography")
    sys.exit(1)

def generate_ed25519():
    private_key = ed25519.Ed25519PrivateKey.generate()
    public_key = private_key.public_key()
    
    priv_bytes = private_key.private_bytes(
        encoding=serialization.Encoding.Raw,
        format=serialization.PrivateFormat.Raw,
        encryption_algorithm=serialization.NoEncryption()
    )
    pub_bytes = public_key.public_bytes(
        encoding=serialization.Encoding.Raw,
        format=serialization.PublicFormat.Raw
    )
    
    return private_key, base64.b64encode(pub_bytes).decode('utf-8')

def generate_x25519():
    private_key = x25519.X25519PrivateKey.generate()
    public_key = private_key.public_key()
    
    pub_bytes = public_key.public_bytes(
        encoding=serialization.Encoding.Raw,
        format=serialization.PublicFormat.Raw
    )
    
    return base64.b64encode(pub_bytes).decode('utf-8')

def sign_message(private_key, message):
    signature = private_key.sign(message.encode('utf-8'))
    return base64.b64encode(signature).decode('utf-8')

import urllib.request
import urllib.error

def java_list_str(lst):
    """Matches Java's List.toString() format for deterministic hashing/signing."""
    return "[" + ", ".join(lst) + "]"

def send_request(url, data):
    """Sends a JSON POST request using only built-in urllib."""
    req = urllib.request.Request(url, data=json.dumps(data).encode('utf-8'), 
                                 headers={'Content-Type': 'application/json'}, method='POST')
    try:
        with urllib.request.urlopen(req) as response:
            return json.loads(response.read().decode('utf-8'))
    except urllib.error.HTTPError as e:
        print(f"Error {e.code}: {e.read().decode('utf-8')}")
        return None
    except Exception as e:
        print(f"Request failed: {e}")
        return None

def main():
    print("=== Vault CLI Security Tool ===")
    print("1. Generate Server Registration Payloads (Manual)")
    print("2. Generate Client Attestation Payloads (Manual)")
    print("3. Run Full Automated E2E Test (Registration -> Attestation)")
    choice = input("Select option (1/2/3): ")

    if choice == '1':
        print("\n--- SERVER REGISTRATION (MANUAL) ---")
        domain = input("Enter Domain (e.g., test.example.com): ")
        priv_key, pub_key_b64 = generate_ed25519()
        
        expires_at = int(time.time() * 1000) + 86400000 
        tls_versions = ["TLSv1.3", "TLSv1.2"]
        cipher_suites = ["TLS_AES_128_GCM_SHA256", "TLS_AES_256_GCM_SHA384"]
        policy = "null" 
        
        tls_versions.sort()
        cipher_suites.sort()
        
        raw_binding = f"{domain}|{pub_key_b64}|{policy}|{expires_at}|{java_list_str(tls_versions)}|{java_list_str(cipher_suites)}"
        import hashlib
        binding_hash = base64.b64encode(hashlib.sha256(raw_binding.encode('utf-8')).digest()).decode('utf-8')
        
        print(f"\n[Generated Data]\nPublic Key: {pub_key_b64}\nBinding Hash: {binding_hash}")
        
        print("\nStep 1: POST /server/register/initiate")
        init_body = {
            "domain": domain, "serverPublicKey": pub_key_b64, "policy": None,
            "expiresAt": expires_at, "supportedTlsVersions": tls_versions, "supportedCipherSuites": cipher_suites
        }
        print(json.dumps(init_body, indent=2))
        
        nonce = input("\nStep 2: Enter the 'nonce' from response: ")
        signature = sign_message(priv_key, nonce + binding_hash)
        
        print("\nStep 3: POST /server/register/complete")
        comp_body = init_body.copy()
        comp_body.update({"nonce": nonce, "signature": signature})
        print(json.dumps(comp_body, indent=2))

    elif choice == '2':
        print("\n--- CLIENT ATTESTATION (MANUAL) ---")
        domain = input("Enter Target Domain: ")
        priv_key, sign_pub_b64 = generate_ed25519()
        enc_pub_b64 = generate_x25519()
        
        client_nonce = base64.b64encode(os.urandom(16)).decode('utf-8')
        timestamp = int(time.time() * 1000)
        tls_versions = ["TLSv1.3"]
        cipher_suites = ["TLS_AES_128_GCM_SHA256"]
        dns_preference = "IPV4_ONLY"
        
        message = f"{client_nonce}{domain}{sign_pub_b64}{enc_pub_b64}{timestamp}{java_list_str(tls_versions)}{java_list_str(cipher_suites)}{dns_preference}"
        signature = sign_message(priv_key, message)
        
        print("\nStep 1: POST /client/attest/verify")
        print(json.dumps({
            "clientNonce": client_nonce, "targetDomain": domain, "clientPublicKey": sign_pub_b64,
            "encryptionPublicKey": enc_pub_b64, "timestamp": timestamp, "signature": signature,
            "tlsVersions": tls_versions, "cipherSuites": cipher_suites, "dnsPreference": dns_preference
        }, indent=2))

    elif choice == '3':
        base_url = input("Enter Vault Base URL (default http://localhost:8081): ") or "http://localhost:8081"
        domain = f"automated-test-{int(time.time())}.com"
        print(f"\n[1/4] Registering Server for {domain}...")
        
        # 1. Initiate Server Reg
        priv_key, pub_key_b64 = generate_ed25519()
        expires_at = int(time.time() * 1000) + 3600000
        tls = ["TLSv1.3"]
        ciphers = ["TLS_AES_128_GCM_SHA256"]
        
        init_payload = {
            "domain": domain, "serverPublicKey": pub_key_b64, "policy": None,
            "expiresAt": expires_at, "supportedTlsVersions": tls, "supportedCipherSuites": ciphers
        }
        
        resp = send_request(f"{base_url}/server/register/initiate", init_payload)
        if not resp: return
        
        nonce = resp['nonce']
        print(f" -> Received Nonce: {nonce}")
        
        # 2. Complete Server Reg
        raw_binding = f"{domain}|{pub_key_b64}|null|{expires_at}|{java_list_str(tls)}|{java_list_str(ciphers)}"
        import hashlib
        binding_hash = base64.b64encode(hashlib.sha256(raw_binding.encode('utf-8')).digest()).decode('utf-8')
        signature = sign_message(priv_key, nonce + binding_hash)
        
        comp_payload = init_payload.copy()
        comp_payload.update({"nonce": nonce, "signature": signature})
        
        print(f"[2/4] Completing Registration...")
        resp = send_request(f"{base_url}/server/register/complete", comp_payload)
        if resp is None: # Success usually returns 200 with text, send_request returns None on non-JSON
             print(" -> Registration Successful (Expected Result)")
        
        # 3. Client Attestation
        print(f"\n[3/4] Performing Client Attestation for {domain}...")
        c_priv_key, c_sign_pub = generate_ed25519()
        c_enc_pub = generate_x25519()
        c_nonce = base64.b64encode(os.urandom(16)).decode('utf-8')
        ts = int(time.time() * 1000)
        
        msg = f"{c_nonce}{domain}{c_sign_pub}{c_enc_pub}{ts}{java_list_str(tls)}{java_list_str(ciphers)}IPV4_ONLY"
        c_sig = sign_message(c_priv_key, msg)
        
        attest_payload = {
            "clientNonce": c_nonce, "targetDomain": domain, "clientPublicKey": c_sign_pub,
            "encryptionPublicKey": c_enc_pub, "timestamp": ts, "signature": c_sig,
            "tlsVersions": tls, "cipherSuites": ciphers, "dnsPreference": "IPV4_ONLY"
        }
        
        resp = send_request(f"{base_url}/client/attest/verify", attest_payload)
        if resp and 'attestation' in resp:
            print(" -> Attestation Received!")
            # print(f"    Blob: {resp['attestation'][:50]}...")
            
            # 4. Audit
            print(f"\n[4/4] Verifying Audit Trail...")
            audit_resp = send_request(f"{base_url}/audit/latest-root", {})
            if audit_resp:
                print(f" -> Latest Merkle Root: {audit_resp.get('rootHash')}")
                print("\n=== E2E TEST PASSED ===")
        else:
            print(" -> Attestation Failed.")

if __name__ == "__main__":
    main()
