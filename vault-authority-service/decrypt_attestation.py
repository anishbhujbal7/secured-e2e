import base64
from cryptography.hazmat.primitives.asymmetric import x25519, ed25519
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives import serialization


# ---------------- INPUTS ----------------
ATTESTATION_B64 = "Z6r8u/KLMSq7pmb/mVdSZhdvuy03elj9ztsesKKhkoMQu7ABYpOQLhqF5VPfcQzBGJSVYDmVuN+CzhOg4/LkFCLK9WrZ5hH+Pj4FQramfGoTWY8p+rBlldxODQGiiKG5xQ9YPS1BoqaBzaMvZWf2b7l08jKtwgp4yQFY3NBCZTZTDx9BO3VWDSf0Dqh0/uN8zekhaz/MKVRDEPKY6zAwZ7HEwJy5+KkBpBzt5/S6Sc1O5UdSw/euKqFBHdC0RKjWRohOQvfQ6NCRrPPUQxxSMe9/NapTKiDS0DXqFtIUD0dMkpwKebPtpvOEpwhGZi8tXiMACZ5duejE2oIsrboGM6HKwY6gSeuEgOK1GWcSEcmaf4GGZsdPi4vUot7K6777uLu9Ayvl/TeFdumKI8IC"
VAULT_SIGNING_PUB_B64 = "Hrci7GaStUWrZj4K7FRxgrQF5Qq46IXDJp9oiATWyMo="
CLIENT_X25519_PRIVATE_B64 = "WJq3PzENjIbYsXvi3UdM2gNxeK1ZXTCdzJ9dP1+3u2M="


# ---------------- HELPERS ----------------
def b64d(s: str) -> bytes:
    return base64.b64decode(s)


# ---------------- LOAD KEYS ----------------
client_priv = x25519.X25519PrivateKey.from_private_bytes(
    b64d(CLIENT_X25519_PRIVATE_B64)
)

vault_signing_pub = ed25519.Ed25519PublicKey.from_public_bytes(
    b64d(VAULT_SIGNING_PUB_B64)
)


# ---------------- DECRYPT ----------------
attestation_bytes = b64d(ATTESTATION_B64)

iv = attestation_bytes[:12]
ciphertext = attestation_bytes[12:]

# Derive shared secret using Vault X25519 public key
# ⚠️ Vault X25519 public key must be known to client
# If you don’t already expose it, you should
VAULT_X25519_PUBLIC_KEY_B64 = "dFmESRjw/d2OeqTVyH3mJ7lnpOYJ8Hb2kP8rZri9pVo="

vault_enc_pub = x25519.X25519PublicKey.from_public_bytes(
    b64d(VAULT_X25519_PUBLIC_KEY_B64)
)

shared_secret = client_priv.exchange(vault_enc_pub)

aesgcm = AESGCM(shared_secret)
plaintext = aesgcm.decrypt(iv, ciphertext, None)

plaintext_str = plaintext.decode("utf-8")
print("\n--- DECRYPTED ATTESTATION ---")
print(plaintext_str)


# ---------------- VERIFY SIGNATURE ----------------
payload, sig_part = plaintext_str.split("|SIG:")
signature = b64d(sig_part)

vault_signing_pub.verify(signature, payload.encode("utf-8"))

print("\n✅ Vault signature verified successfully")
