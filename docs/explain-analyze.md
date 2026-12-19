
#  EXPLAIN-ANALYZE

## 1. BEFORE ADDING INDEXES

### Query 1: Find All Transactions Associated with an Account

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT *
FROM bank_transaction
WHERE source_id = '01a28466-5a20-75cb-8718-c14233d1c334'
   OR destination_id = '01a28466-5a20-75cb-8718-c14233d1c334'
ORDER BY id DESC
LIMIT 50;
```

**Execution Plan:**

```text
Limit
  (cost=1375.11..1375.23 rows=49 width=83)
  (actual time=4.489..4.494 rows=33 loops=1)

  -> Sort
       Sort Key: id DESC
       Sort Method: quicksort
       Memory: 29kB

       -> Seq Scan on bank_transaction
            Filter: (
              source_id = '01a28466-5a20-75cb-8718-c14233d1c334'
              OR
              destination_id = '01a28466-5a20-75cb-8718-c14233d1c334'
            )
            Rows Removed by Filter: 48549
            Buffers: shared hit=645

Planning Time: 1.035 ms
Execution Time: 4.519 ms
```

**Observation:**

PostgreSQL performed a Sequential Scan and checked approximately 48,582 records to find only 33 matching transactions. It then sorted the matching records before applying LIMIT. Scanning the entire table to find a small number of matching records is inefficient.

### Query 2: Find the Audit Record of the Latest Transaction

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT *
FROM transaction_audit
WHERE transaction_id = (
    SELECT transaction_id
    FROM bank_transaction
    ORDER BY id DESC
    LIMIT 1
);
```

**Execution Plan:**

```text
Seq Scan on transaction_audit
  (cost=0.33..1119.60 rows=1 width=49)
  (actual time=4.693..4.761 rows=1 loops=1)

  Filter: ((transaction_id)::text = ((InitPlan 1).col1)::text)
  Rows Removed by Filter: 48581
  Buffers: shared hit=515

  InitPlan 1
    -> Limit
         -> Index Scan Backward using bank_transaction_pkey
              (actual time=0.012..0.012 rows=1 loops=1)

Planning Time: 0.213 ms
Execution Time: 4.786 ms
```

**Observation:**

PostgreSQL efficiently found the latest transaction using the primary key index. However, it performed a Sequential Scan on transaction_audit, checking approximately 48,582 records to find the required audit record. The transaction_id column did not have an index.

### Query 3: Find the Account Associated with a Customer

```sql
SELECT *
FROM account
WHERE cust_id = (
    SELECT cust_id
    FROM account
    WHERE id = '01a28466-5a1d-7578-a679-b25234b5e30b'
);
```

**Execution Plan:**

```text
Seq Scan on account
  (cost=8.29..180.79 rows=1 width=39)
  (actual time=0.249..0.291 rows=1 loops=1)

  Filter: (cust_id = (InitPlan 1).col1)
  Rows Removed by Filter: 999
  Buffers: shared hit=163

  InitPlan 1
    -> Index Scan using account_pkey
         (actual time=0.009..0.010 rows=1 loops=1)

Planning Time: 0.158 ms
Execution Time: 0.306 ms
```

**Observation:**

PostgreSQL used the primary key index to find the customer ID but performed a Sequential Scan to find the account using cust_id. It checked all 1,000 account records, removing 999 records through filtering. An index on cust_id was missing.

### Query 4: Find the Latest Unsuccessful Transaction Requests

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT *
FROM transaction_request
WHERE outcome <> 'SUCCESS'
ORDER BY request_id DESC
LIMIT 50;
```

**Execution Plan:**

```text
Limit
  (cost=0.29..47.43 rows=50 width=177)
  (actual time=0.036..0.355 rows=50 loops=1)

  -> Index Scan Backward using transaction_request_pkey
       Filter: ((outcome)::text <> 'SUCCESS'::text)
       Rows Removed by Filter: 1141
       Buffers: shared hit=1195

Planning Time: 0.263 ms
Execution Time: 0.405 ms
```

**Observation:**

PostgreSQL used the primary key index to retrieve records in descending order. However, it still had to filter successful transactions while searching for unsuccessful ones. It skipped 1,141 successful records to retrieve 50 unsuccessful records.

---

## 2. INDEXES ADDED

To optimize the above queries, the following indexes were created:

```sql
CREATE INDEX idx_account_cust
ON account (cust_id);

CREATE INDEX idx_txn_source
ON bank_transaction (source_id, id DESC);

CREATE INDEX idx_txn_dest
ON bank_transaction (destination_id, id DESC);

CREATE INDEX idx_audit_txn
ON transaction_audit (transaction_id);

CREATE INDEX idx_request_problem
ON transaction_request (request_id DESC)
WHERE outcome <> 'SUCCESS';

ANALYZE;
```

**Purpose of Each Index:**

1. idx_account_cust: Helps PostgreSQL quickly find accounts using customer ID.
2. idx_txn_source: Helps retrieve transactions using the source account ID.
3. idx_txn_dest: Helps retrieve transactions using the destination account ID.
4. idx_audit_txn: Helps retrieve audit records using transaction ID.
5. idx_request_problem: Helps retrieve unsuccessful transaction requests without scanning successful records.

The last index is a partial index because it stores only records satisfying outcome <> 'SUCCESS'. This reduces the number of index entries PostgreSQL needs to search.

---

## 3. AFTER ADDING INDEXES

### Query 1: Find All Transactions Associated with an Account

**Execution Plan:**

```text
Limit
  (cost=164.05..164.17 rows=49 width=83)
  (actual time=0.235..0.244 rows=33 loops=1)

  -> Sort
       Sort Key: id DESC
       Sort Method: quicksort
       Memory: 29kB

       -> Bitmap Heap Scan on bank_transaction
            Recheck Cond: (
              source_id = '01a28466-5a20-75cb-8718-c14233d1c334'
              OR
              destination_id = '01a28466-5a20-75cb-8718-c14233d1c334'
            )
            Heap Blocks: exact=33

            -> BitmapOr
                 -> Bitmap Index Scan on idx_txn_source
                      Index Cond: (source_id = '...')

                 -> Bitmap Index Scan on idx_txn_dest
                      Index Cond: (destination_id = '...')

Planning Time: 4.963 ms
Execution Time: 0.280 ms
```

**Observation:**

PostgreSQL now uses both indexes through Bitmap Index Scans. BitmapOr combines the results, and Bitmap Heap Scan retrieves the matching transaction records. Instead of scanning the entire table, PostgreSQL accesses only the relevant records. The execution time decreased from 4.519 ms to 0.280 ms.

### Query 2: Find the Audit Record of the Latest Transaction

**Execution Plan:**

```text
Index Scan using idx_audit_txn on transaction_audit
  (cost=0.62..8.64 rows=1 width=49)
  (actual time=0.066..0.068 rows=1 loops=1)

  Index Cond: ((transaction_id)::text = ((InitPlan 1).col1)::text)
  Index Searches: 1
  Buffers: shared hit=4 read=2

  InitPlan 1
    -> Limit
         -> Index Scan Backward using bank_transaction_pkey
              (actual time=0.014..0.014 rows=1 loops=1)

Planning Time: 2.428 ms
Execution Time: 0.089 ms
```

**Observation:**

PostgreSQL now uses idx_audit_txn to directly locate the required audit record. The Sequential Scan has been eliminated, significantly reducing the number of records accessed. The execution time decreased from 4.786 ms to 0.089 ms.

### Query 3: Find the Account Associated with a Customer

**Execution Plan:**

```text
Index Scan using idx_account_cust on account
  (cost=8.57..16.59 rows=1 width=39)
  (actual time=0.031..0.031 rows=1 loops=1)

  Index Cond: (cust_id = (InitPlan 1).col1)
  Index Searches: 1
  Buffers: shared hit=4 read=2

  InitPlan 1
    -> Index Scan using account_pkey on account account_1
         (actual time=0.005..0.005 rows=1 loops=1)

Planning Time: 3.943 ms
Execution Time: 0.048 ms
```

**Observation:**

PostgreSQL now uses the primary key index to retrieve the customer ID and idx_account_cust to locate the associated account. The Sequential Scan has been eliminated. The execution time decreased from 0.306 ms to 0.048 ms.

### Query 4: Find the Latest Unsuccessful Transaction Requests

**Execution Plan:**

```text
Limit
  (cost=0.28..2.75 rows=50 width=177)
  (actual time=0.032..0.074 rows=50 loops=1)

  -> Index Scan using idx_request_problem on transaction_request
       (cost=0.28..123.03 rows=2482 width=177)
       (actual time=0.030..0.069 rows=50 loops=1)

       Index Searches: 1
       Buffers: shared hit=48 read=2

Planning Time: 2.118 ms
Execution Time: 0.089 ms
```

**Observation:**

PostgreSQL now uses the partial index idx_request_problem. Since this index contains only unsuccessful requests, PostgreSQL can directly retrieve the latest 50 unsuccessful records without scanning successful records. The execution time decreased from 0.405 ms to 0.089 ms.

---

## 4. BEFORE VS AFTER PERFORMANCE COMPARISON

| Query | Before (ms) | After (ms) | Improvement |
|---|---:|---:|---:|
| Account transactions | 4.519 | 0.280 | 93.8% |
| Latest transaction audit | 4.786 | 0.089 | 98.1% |
| Account lookup | 0.306 | 0.048 | 84.3% |
| Unsuccessful requests | 0.405 | 0.089 | 78.0% |

---

## 5. CONCLUSION

Adding indexes significantly improved the execution performance of all four queries. PostgreSQL was able to replace expensive Sequential Scans with Index Scans and Bitmap Index Scans wherever appropriate. The biggest improvement was observed in retrieving transaction audit records, where execution time decreased from 4.786 ms to 0.089 ms.

The indexes were selected based on the columns used in WHERE conditions, filtering conditions, and sorting operations. The partial index further improved performance by storing only unsuccessful transaction requests, avoiding unnecessary scanning of successful records.

Overall, this experiment demonstrates that proper indexing reduces query execution time and unnecessary database scanning, improving database efficiency. However, indexes also require additional storage and introduce overhead during INSERT, UPDATE, and DELETE operations, so they should be created according to actual query requirements.
