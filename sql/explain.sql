-- explain.sql
-- Reproduces the before/after measurements in docs/INDEXES.md.
-- Needs data: run the simulator first (about 48,000 stored transactions).
-- On the small seed.sql data Postgres prefers Seq Scans and the comparison shows nothing.
-- WARNING: this file drops and recreates the five idx_* indexes.
--          Do not run it while the simulator or the application is busy.
-- Run one block at a time and compare the "Execution Time" line.

-- =====================================================================
-- STEP 1: BEFORE (indexes dropped)
-- =====================================================================
DROP INDEX IF EXISTS idx_account_cust, idx_txn_source, idx_txn_dest,
                     idx_audit_txn, idx_request_problem;
ANALYZE;

-- Q1: 50 newest transactions of one account (source OR destination).
-- The account is the one with the fewest transactions as source (a quiet account).
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM bank_transaction
WHERE source_id = (SELECT source_id FROM bank_transaction
                   WHERE source_id IS NOT NULL
                   GROUP BY source_id ORDER BY count(*) ASC LIMIT 1)
   OR destination_id = (SELECT source_id FROM bank_transaction
WHERE source_id IS NOT NULL
GROUP BY source_id ORDER BY count(*) ASC LIMIT 1)
ORDER BY id DESC LIMIT 50;

-- Q2: audit row of one transaction
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM transaction_audit
WHERE transaction_id = (SELECT transaction_id FROM bank_transaction
                        ORDER BY id DESC LIMIT 1);

-- Q3: accounts of one customer
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM account
WHERE cust_id = (SELECT cust_id FROM account LIMIT 1);

-- Q4: 50 newest requests that did not succeed
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM transaction_request
WHERE outcome <> 'SUCCESS'
ORDER BY request_id DESC LIMIT 50;

-- =====================================================================
-- STEP 2: create the indexes (same definitions as schema.sql)
-- =====================================================================
CREATE INDEX idx_account_cust    ON account (cust_id);
CREATE INDEX idx_txn_source      ON bank_transaction (source_id, id DESC);
CREATE INDEX idx_txn_dest        ON bank_transaction (destination_id, id DESC);
CREATE INDEX idx_audit_txn       ON transaction_audit (transaction_id);
CREATE INDEX idx_request_problem ON transaction_request (request_id DESC)
    WHERE outcome <> 'SUCCESS';
ANALYZE;

-- =====================================================================
-- STEP 3: AFTER (same four queries, unchanged)
-- =====================================================================

-- Q1
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM bank_transaction
WHERE source_id = (SELECT source_id FROM bank_transaction
                   WHERE source_id IS NOT NULL
                   GROUP BY source_id ORDER BY count(*) ASC LIMIT 1)
   OR destination_id = (SELECT source_id FROM bank_transaction
WHERE source_id IS NOT NULL
GROUP BY source_id ORDER BY count(*) ASC LIMIT 1)
ORDER BY id DESC LIMIT 50;

-- Q2
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM transaction_audit
WHERE transaction_id = (SELECT transaction_id FROM bank_transaction
                        ORDER BY id DESC LIMIT 1);

-- Q3
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM account
WHERE cust_id = (SELECT cust_id FROM account LIMIT 1);

-- Q4
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM transaction_request
WHERE outcome <> 'SUCCESS'
ORDER BY request_id DESC LIMIT 50;