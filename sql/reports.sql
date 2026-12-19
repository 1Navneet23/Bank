 

-- ---------------------------------------------------------------------
-- Report 1: top 10 accounts by transaction volume
-- ---------------------------------------------------------------------
SELECT account_id,
       count(*)    AS transaction_count,
       sum(amount) AS total_amount
FROM (
    SELECT source_id AS account_id, amount
    FROM bank_transaction
    WHERE source_id IS NOT NULL AND status = 'SUCCESS'
    UNION ALL
    SELECT destination_id AS account_id, amount
    FROM bank_transaction
    WHERE destination_id IS NOT NULL AND status = 'SUCCESS'
) AS movements
GROUP BY account_id
ORDER BY transaction_count DESC, total_amount DESC
LIMIT 10;

-- ---------------------------------------------------------------------
-- Result
-- ---------------------------------------------------------------------



--"01a28466-5a1d-7578-a679-b25234b5e30b"	1343	331126.45
--"01a28466-5a1d-747b-bb37-052971fb0ce0"	1333	327736.65
--"01a28466-5a1b-75d1-8b5a-37c9a2168ff1"	1324	331643.47
--"01a28466-5a1d-75cd-896c-e11e3e8fb9c8"	1302	323884.66
--"01a28466-5a1d-7606-81b3-93de8960adea"	1297	333038.95
--"01a28466-5a1d-759b-a42b-dbe780d58c98"	1289	323583.04
--"01a28466-5a1d-75e5-8af5-2482c21d2e45"	1283	318794.26
--"01a28466-5a1d-7635-92bc-13a7af3c45a0"	1281	316609.02
--"01a28466-5a1d-7550-93cc-5d63ef2875ea"	1274	318420.13
--"01a28466-5a1d-75b0-8b25-4107117ad074"	1247	312287.03

-- ---------------------------------------------------------------------
-- Report 2: failed transactions grouped by reason
-- ---------------------------------------------------------------------
SELECT outcome,
       error_category,
       count(*) AS total
FROM transaction_request
WHERE outcome <> 'SUCCESS'
GROUP BY outcome, error_category
ORDER BY total DESC;


-- ---------------------------------------------------------------------
-- Result
-- ---------------------------------------------------------------------


--"REJECTED"	"DUPLICATE_TRANSACTION"	924
--"REJECTED"	"INSUFFICIENT_BALANCE"	517
--"REJECTED"	"ACCOUNT_INACTIVE"	506
--"REJECTED"	"INVALID_TRANSACTION"	494

-- ---------------------------------------------------------------------
-- Report 3: daily transaction amount by type
-- ---------------------------------------------------------------------
SELECT CAST(created_at AS DATE) AS transaction_date,
       transaction_type,
       count(*)                 AS transactions,
       sum(amount)              AS total_amount
FROM bank_transaction
WHERE status = 'SUCCESS'
GROUP BY transaction_date, transaction_type
ORDER BY transaction_date, transaction_type;

-- ---------------------------------------------------------------------
-- Result
-- ---------------------------------------------------------------------


--"2026-12-17"	"DEPOSIT"	17341	4325812.95
--"2026-12-17"	"TRANSFER"	15239	3797553.63
--"2026-12-17"	"WITHDRAWAL"	14979	3748623.72
-- ---------------------------------------------------------------------
-- Report 4: accounts with more than N transactions
-- ---------------------------------------------------------------------
SELECT account_id,
       count(account_id) AS transaction_count
FROM (
    SELECT source_id AS account_id
    FROM bank_transaction
    WHERE source_id IS NOT NULL
    UNION ALL
    SELECT destination_id AS account_id
    FROM bank_transaction
    WHERE destination_id IS NOT NULL
) AS movements
GROUP BY account_id
HAVING count(account_id) >1300         
ORDER BY transaction_count DESC;


-- ---------------------------------------------------------------------
-- Result
-- ---------------------------------------------------------------------


--"01a28466-5a1d-7578-a679-b25234b5e30b"	1356
--"01a28466-5a1d-747b-bb37-052971fb0ce0"	1352
--"01a28466-5a1b-75d1-8b5a-37c9a2168ff1"	1342
--"01a28466-5a1d-75cd-896c-e11e3e8fb9c8"	1314
--"01a28466-5a1d-7606-81b3-93de8960adea"	1309
--"01a28466-5a1d-759b-a42b-dbe780d58c98"	1307
-- ---------------------------------------------------------------------
-- Report 5: complete transaction history of one customer 
-- ---------------------------------------------------------------------
SELECT DISTINCT bank_transaction.transaction_id,
       bank_transaction.transaction_type,
       bank_transaction.status,
       bank_transaction.source_id,
       bank_transaction.destination_id,
       bank_transaction.amount,
       bank_transaction.created_at
FROM (
    SELECT customer.customer_id AS customer_id,
           customer.name,
           account.id AS account_id
    FROM customer
    JOIN account ON customer.customer_id = account.cust_id
) AS account
JOIN bank_transaction
  ON account.account_id = bank_transaction.source_id
  OR account.account_id = bank_transaction.destination_id
WHERE account.customer_id = 2
ORDER BY bank_transaction.created_at DESC, bank_transaction.transaction_id;

-- ---------------------------------------------------------------------
-- Result
-- ---------------------------------------------------------------------


--"TXN00049989"	"TRANSFER"	"SUCCESS"	"01a28466-5a1d-747b-bb37-052971fb0ce0"
--"TXN00049954"	"TRANSFER"	"SUCCESS"	"01a28466-5a1d-747b-bb37-052971fb0ce0"
--"TXN00049920"	"TRANSFER"	"SUCCESS"	"01a28466-5a21-7766-8566-adc62711f13a"
--"TXN00049844"	"TRANSFER"	"SUCCESS"	"01a28466-5a1f-73f7-b889-f09d38238310"
--"TXN00049843"	"WITHDRAWAL"	"SUCCESS"	"01a28466-5a1d-747b-bb37-052971fb0ce0"
--"TXN00049763"	"WITHDRAWAL"	"SUCCESS"	"01a28466-5a1d-747b-bb37-052971fb0ce0"
--"TXN00049745"	"TRANSFER"	"SUCCESS"	"01a28466-5a1d-747b-bb37-052971fb0ce0"
--"TXN00049584"	"TRANSFER"	"SUCCESS"	"01a28466-5a20-7d5d-977e-5b5aa105aa08"