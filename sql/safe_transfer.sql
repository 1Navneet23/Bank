-- =====================================================================
-- Safe monetary update in plain SQL (illustration)
--
-- The application does this in Java (TransactionService). This file shows the same rules written
-- directly in SQL, so the money logic can also be read, run and tested inside the database:
--   1. lock both accounts, always in sorted id order (no deadlock between opposite transfers)
--   2. check the rules AFTER the locks are held (so the balance cannot change underneath)
--   3. update both balances, write the transaction and audit rows
--   4. everything commits together or not at all (a function runs inside one transaction)
-- The CHECK (balance >= 0) and the UNIQUE (transaction_id) constraints stay as the last line of defence.
--
-- Run the whole file on a database that already has the schema and some accounts
-- (seed.sql or a simulator run). It only adds a function and 4 demo transactions with ids SQL-DEMO-n.
-- =====================================================================

CREATE OR REPLACE FUNCTION safe_transfer(p_txn_id varchar, p_from uuid, p_to uuid, p_amount numeric)
RETURNS text
LANGUAGE plpgsql
AS $$
DECLARE
v_balance numeric;
BEGIN
    IF p_amount IS NULL OR p_amount <= 0 OR p_from = p_to THEN
        RETURN 'INVALID_TRANSACTION';
END IF;

    -- 1. Lock both rows. ORDER BY id makes every transaction take the smaller id first.
    PERFORM 1 FROM account WHERE id IN (p_from, p_to) ORDER BY id FOR UPDATE;

-- 2. Rules, checked while the locks are held.
IF (SELECT count(*) FROM account WHERE id IN (p_from, p_to)) < 2 THEN
        RETURN 'ACCOUNT_NOT_FOUND';
END IF;
    IF EXISTS (SELECT 1 FROM bank_transaction WHERE transaction_id = p_txn_id) THEN
        RETURN 'DUPLICATE_TRANSACTION';
END IF;
    IF (SELECT count(*) FROM account WHERE id IN (p_from, p_to) AND status = 'ACTIVE') < 2 THEN
        RETURN 'ACCOUNT_INACTIVE';
END IF;
SELECT balance INTO v_balance FROM account WHERE id = p_from;
IF v_balance < p_amount THEN
        RETURN 'INSUFFICIENT_BALANCE';
END IF;

    -- 3. Apply the change and record it.
UPDATE account SET balance = balance - p_amount WHERE id = p_from;
UPDATE account SET balance = balance + p_amount WHERE id = p_to;
INSERT INTO bank_transaction (transaction_id, transaction_type, amount, status, source_id, destination_id)
VALUES (p_txn_id, 'TRANSFER', p_amount, 'SUCCESS', p_from, p_to);
INSERT INTO transaction_audit (transaction_id, thread_name, duration)
VALUES (p_txn_id, 'sql-demo', 0);

RETURN 'SUCCESS';
END;
$$;

-- ---------------------------------------------------------------------
-- Demo: pick the two lowest-id ACTIVE accounts that have at least 1000, then try four transfers.
-- ---------------------------------------------------------------------
WITH pair AS (
    SELECT (array_agg(id ORDER BY id))[1] AS a, (array_agg(id ORDER BY id))[2] AS b
FROM (SELECT id FROM account WHERE status = 'ACTIVE' AND balance >= 1000 ORDER BY id LIMIT 2) t
    )
SELECT 'SQL-DEMO-1' AS txn, safe_transfer('SQL-DEMO-1', a, b, 100)        AS result FROM pair   -- expect SUCCESS
UNION ALL
SELECT 'SQL-DEMO-1 again',  safe_transfer('SQL-DEMO-1', a, b, 100)        FROM pair             -- expect DUPLICATE_TRANSACTION
UNION ALL
SELECT 'SQL-DEMO-2 too much', safe_transfer('SQL-DEMO-2', a, b, 999999999) FROM pair            -- expect INSUFFICIENT_BALANCE
UNION ALL
SELECT 'SQL-DEMO-3 negative', safe_transfer('SQL-DEMO-3', a, b, -5)       FROM pair;           -- expect INVALID_TRANSACTION

-- Money is conserved: total of all balances before and after a transfer is the same.
SELECT sum(balance) AS total_of_all_balances FROM account;