import hashlib

def compute_entry_hash(event_type, data_hash_hex, prev_root_hash_hex, signature_hex):
    sha256 = hashlib.sha256()
    sha256.update(event_type.encode('utf-8'))
    sha256.update(bytes.fromhex(data_hash_hex))
    sha256.update(bytes.fromhex(prev_root_hash_hex))
    sha256.update(bytes.fromhex(signature_hex))
    return sha256.hexdigest().upper()

# Entry 672
event_672 = "ADMIN_SYSTEM_LIFECYCLE"
data_672 = "05111845AE86251597E13CD400C140038F971CACFF6FCF79466AD7BCFA164591"
prev_672 = "0000000000000000000000000000000000000000000000000000000000000000"
sig_672 = "354634E48CEF0F8B87FD20E67A87C3689B553B63468E9C276CDECCF245805FE1156BF39171E709DAAED09440D6AADB889E2EA4B33EF17A163DCAB7DDB41D4205"

hash_672 = compute_entry_hash(event_672, data_672, prev_672, sig_672)
print(f"Computed Hash 672: {hash_672}")

# Entry 673 from DB
prev_673_db = "FA62551E653C1A86FAE0F88F98B57113A60E3F2B4E02FB97B377D4845392E0D6"
print(f"DB prev_root_hash 673: {prev_673_db}")
print(f"Matches? {hash_672 == prev_673_db}")

# Now check 673 -> 674
event_673 = "SINGLE_ENTRY"
data_673 = "6461746100000000000000000000000000000000000000000000000000000000"
prev_673 = "FA62551E653C1A86FAE0F88F98B57113A60E3F2B4E02FB97B377D4845392E0D6"
sig_673 = "AB18F41192C6019FC102318B2EFEFB6751885B82C6C870FC63FE30A49D13A72FF0F29C6B2F9E9C3C9794831E73FF39E5DC31300BF9A2BED91D073AAF3AA7CE0C"

hash_673 = compute_entry_hash(event_673, data_673, prev_673, sig_673)
print(f"Computed Hash 673: {hash_673}")

# Entry 674 from DB
prev_674_db = "0000000000000000000000000000000000000000000000000000000000000000"
print(f"DB prev_root_hash 674: {prev_674_db}")
print(f"Matches? {hash_673 == prev_674_db}")
