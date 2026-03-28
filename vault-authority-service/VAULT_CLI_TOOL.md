# Vault Security CLI Tool Guide

This document contains a standalone Python tool to interact with the Vault Authority Service. It supports generating signed payloads for manual testing (Postman) and running automated end-to-end security tests.

## Prerequisites

1. **Python 3.8+**
2. **Cryptography Library**:
   ```bash
   pip install cryptography
   ```

## The Tool (`vault_cli.py`)

Copy the code below into a file named `vault_cli.py`:

```python
import base64
import json
import os
import sys
import time
import hashlib
import urllib.request
import urllib.error
from cryptography.hazmat.primitives.asymmetric import ed25519, x25519
from cryptography.hazmat.primitives import serialization

def generate_ed25519():
    private_key = ed25519.Ed25519PrivateKey.generate()
    public_key = private_key.public_key()
    pub_bytes = public_key.public_bytes(serialization.Encoding.Raw, serialization.PublicFormat.Raw)
    return private_key, base64.b64encode(pub_bytes).decode('utf-8')

def generate_x25519():
    private_key = x25519.X25519PrivateKey.generate()
    public_key = private_key.public_key()
    pub_bytes = public_key.public_bytes(serialization.Encoding.Raw, serialization.PublicFormat.Raw)
    return base64.b64encode(pub_bytes).decode('utf-8')

def sign_message(private_key, message):
    signature = private_key.sign(message.encode('utf-8'))
    return base64.b64encode(signature).decode('utf-8')

def java_list_str(lst):
    return "[" + ", ".join(lst) + "]"

def send_request(url, data):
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
    print("=== Vault Security Tool ===")
    print("1. Generate Server Registration Payloads")
    print("2. Generate Client Attestation Payloads")
    print("3. Run Full Automated E2E Test")
    choice = input("Select option: ")

    if choice == '1':
        domain = input("Domain: ")
        priv, pub = generate_ed25519()
        expires = int(time.time() * 1000) + 86400000
        tls, ciphers = ["TLSv1.3"], ["TLS_AES_128_GCM_SHA256"]
        
        raw_b = f"{domain}|{pub}|null|{expires}|{java_list_str(tls)}|{java_list_str(ciphers)}"
        b_hash = base64.b64encode(hashlib.sha256(raw_b.encode('utf-8')).digest()).decode('utf-8')
        
        print(f"\nPhase 1 Payload (POST /server/register/initiate):\n{json.dumps({'domain':domain,'serverPublicKey':pub,'policy':None,'expiresAt':expires,'supportedTlsVersions':tls,'supportedCipherSuites':ciphers}, indent=2)}")
        nonce = input("\nEnter Nonce from response: ")
        sig = sign_message(priv, nonce + b_hash)
        print(f"\nPhase 2 Payload (POST /server/register/complete):\n{json.dumps({'nonce':nonce,'domain':domain,'serverPublicKey':pub,'signature':sig,'policy':None,'expiresAt':expires,'supportedTlsVersions':tls,'supportedCipherSuites':ciphers}, indent=2)}")

    elif choice == '2':
        domain = input("Target Domain: ")
        priv, s_pub = generate_ed25519()
        e_pub = generate_x25519()
        c_nonce = base64.b64encode(os.urandom(16)).decode('utf-8')
        ts = int(time.time() * 1000)
        tls, ciphers = ["TLSv1.3"], ["TLS_AES_128_GCM_SHA256"]
        dns_pref = True # Boolean: True for DNS resolution, False otherwise
        
        msg = f"{c_nonce}{domain}{s_pub}{e_pub}{ts}{java_list_str(tls)}{java_list_str(ciphers)}{str(dns_pref).lower()}"
        sig = sign_message(priv, msg)
        print(f"\nAttestation Payload (POST /client/attest/verify):\n{json.dumps({'clientNonce':c_nonce,'targetDomain':domain,'clientPublicKey':s_pub,'encryptionPublicKey':e_pub,'timestamp':ts,'signature':sig,'tlsVersions':tls,'cipherSuites':ciphers,'dnsPreference':dns_pref}, indent=2)}")

    elif choice == '3':
        url = input("Vault URL (default http://localhost:8081): ") or "http://localhost:8081"
        domain = f"test-{int(time.time())}.com"
        print(f"Testing {domain}...")
        
        # 1. Reg Initiate
        priv, pub = generate_ed25519()
        exp = int(time.time()*1000)+3600000
        p1 = {"domain":domain,"serverPublicKey":pub,"policy":None,"expiresAt":exp,"supportedTlsVersions":["TLSv1.3"],"supportedCipherSuites":["TLS_AES_128_GCM_SHA256"]}
        r1 = send_request(f"{url}/server/register/initiate", p1)
        if not r1: return
        
        # 2. Reg Complete
        raw_b = f"{domain}|{pub}|null|{exp}|[TLSv1.3]|[TLS_AES_128_GCM_SHA256]"
        b_hash = base64.b64encode(hashlib.sha256(raw_b.encode('utf-8')).digest()).decode('utf-8')
        p2 = p1.copy(); p2.update({"nonce":r1['nonce'], "signature":sign_message(priv, r1['nonce']+b_hash)})
        print("Registering...")
        send_request(f"{url}/server/register/complete", p2)
        
        # 3. Attestation
        print("Attesting...")
        cp, c_pub = generate_ed25519(); ce_pub = generate_x25519(); cn = base64.b64encode(os.urandom(16)).decode('utf-8'); ts = int(time.time()*1000)
        tls, ciphers, dns_pref = ["TLSv1.3"], ["TLS_AES_128_GCM_SHA256"], True
        msg = f"{cn}{domain}{c_pub}{ce_pub}{ts}{java_list_str(tls)}{java_list_str(ciphers)}{str(dns_pref).lower()}"
        at_p = {"clientNonce":cn,"targetDomain":domain,"clientPublicKey":c_pub,"encryptionPublicKey":ce_pub,"timestamp":ts,"signature":sign_message(cp, msg),"tlsVersions":tls,"cipherSuites":ciphers,"dnsPreference":dns_pref}
        r3 = send_request(f"{url}/client/attest/verify", at_p)
        if r3 and 'attestation' in r3:
            print("SUCCESS: End-to-End Trust Cycle Verified!")
        else:
            print("FAILED.")

if __name__ == "__main__":
    main()
```

## How to use anywhere

1. **Standalone Deployment**: You can copy this Markdown or just the Code block into any environment that can reach the Vault Server.
2. **Automated Testing**: Use Option 3 to verify if a Vault instance is running correctly and accepting registrations/attestations.
3. **Debugging**: Use Option 1 and 2 to generate payloads if you prefer using Postman for fine-grained inspection.

---
**Vault Authority Security Team**
