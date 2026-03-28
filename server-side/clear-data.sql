-- Clear all test data from server database
DELETE FROM messages;
DELETE FROM clients;

-- Verify deletion
SELECT 'Messages remaining: ' || COUNT(*) FROM messages;
SELECT 'Clients remaining: ' || COUNT(*) FROM clients;
