import hashlib
import mysql.connector

def compute_entry_hash(event_type, data_hash, prev_root_hash, signature):
    sha256 = hashlib.sha256()
    sha256.update(event_type.encode('utf-8'))
    sha256.update(data_hash)
    sha256.update(prev_root_hash)
    sha256.update(signature)
    return sha256.digest()

def repair_chain():
    try:
        conn = mysql.connector.connect(
            host="localhost",
            user="root",
            password="2005",
            database="vault_authority_db"
        )
        cursor = conn.cursor(dictionary=True)

        print("Fetching log entries...")
        cursor.execute("SELECT * FROM transparency_log ORDER BY id ASC")
        entries = cursor.fetchall()

        if not entries:
            print("No entries to repair.")
            return

        print(f"Total entries: {len(entries)}")
        
        # The first entry (by ID) in the table will be our new genesis if it's not actually ID 1
        # or we just keep its prev_root_hash as is (usually zeros if it started a new chain)
        
        last_hash = entries[0]['prev_root_hash'] # Start with what the first entry has
        
        for i in range(len(entries)):
            entry = entries[i]
            current_id = entry['id']
            current_prev_hash = entry['prev_root_hash']
            
            # Check if this entry's prev_root_hash matches the last_hash
            if current_prev_hash != last_hash:
                print(f"Repairing entry {current_id}: Updating prev_root_hash")
                print(f"  Old: {current_prev_hash.hex().upper()}")
                print(f"  New: {last_hash.hex().upper()}")
                
                update_query = "UPDATE transparency_log SET prev_root_hash = %s WHERE id = %s"
                cursor.execute(update_query, (last_hash, current_id))
            else:
                print(f"Entry {current_id} link is OK.")
            
            # Compute hash of this entry to be the next one's prev_root_hash
            last_hash = compute_entry_hash(
                entry['event_type'],
                entry['data_hash'],
                last_hash, # Use the one we just (potentially) updated
                entry['signature']
            )

        conn.commit()
        print("Chain repair completed successfully.")

    except Exception as e:
        print(f"Error: {e}")
    finally:
        if 'conn' in locals() and conn.is_connected():
            cursor.close()
            conn.close()

if __name__ == "__main__":
    repair_chain()
