-- seed.sql

-- Customers
INSERT INTO customer (name, contact) VALUES
    ('Asha Rao',    '9876500001'),
    ('Vikram Shah', '9876500002');

-- Accounts (balances already include the transactions below)
INSERT INTO account (id, cust_id, balance, status) VALUES
    ('a0000000-0000-7000-8000-000000000001',
     (SELECT customer_id FROM customer WHERE contact = '9876500001'), 3500.00, 'ACTIVE'),
    ('a0000000-0000-7000-8000-000000000002',
     (SELECT customer_id FROM customer WHERE contact = '9876500002'), 2500.00, 'ACTIVE');

-- Transactions
INSERT INTO bank_transaction
    (transaction_id, transaction_type, amount, status, source_id, destination_id) VALUES
    ('SEED-001', 'DEPOSIT',    5000.00, 'SUCCESS', NULL,
        'a0000000-0000-7000-8000-000000000001'),
    ('SEED-002', 'DEPOSIT',    2000.00, 'SUCCESS', NULL,
        'a0000000-0000-7000-8000-000000000002'),
    ('SEED-003', 'WITHDRAWAL', 1000.00, 'SUCCESS',
        'a0000000-0000-7000-8000-000000000001', NULL),
    ('SEED-004', 'TRANSFER',    500.00, 'SUCCESS',
        'a0000000-0000-7000-8000-000000000001',
        'a0000000-0000-7000-8000-000000000002');

-- One audit row per transaction
INSERT INTO transaction_audit (transaction_id, thread_name, duration)
SELECT transaction_id, 'seed', 5 FROM bank_transaction;

-- One request-log row per transaction
INSERT INTO transaction_request
    (transaction_id, transaction_type, source_account, destination_account, amount, outcome)
SELECT transaction_id, transaction_type, source_id::text, destination_id::text, amount, status
FROM bank_transaction;

ANALYZE;