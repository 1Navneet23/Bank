# Index choices and EXPLAIN ANALYZE

All indexes are created in `sql/schema.sql`. The queries used for the measurements are in `sql/explain.sql`.
Measured on PostgreSQL 18 with about 48,500 stored transactions, 1,000 accounts and about 50,000 request rows
(the data left behind by the load simulator), after `ANALYZE`.

## 1. The indexes and why each exists

PostgreSQL creates an index for every `PRIMARY KEY` and `UNIQUE` constraint by itself. It does **not** create one for a
foreign-key column, so those were added where the application searches by that column.

| Index | Columns | Used by | Reason |
|---|---|---|---|
| `bank_transaction_transaction_id_key` (automatic) | `transaction_id` | every money request | The unique constraint **is** the database half of idempotency. It also answers "has this id been used?". |
| `idx_txn_source` | `source_id, id DESC` | customer history, report 5 | Finds the transactions where an account is the source without reading the whole table. `id DESC` matches "newest first". |
| `idx_txn_dest` | `destination_id, id DESC` | customer history, report 5 | The same for the destination side. |
| `idx_account_cust` | `cust_id` | login, "my accounts", find by phone | All accounts of one customer. |
| `idx_audit_txn` | `transaction_id` | tracing one transaction | Finds the audit row of a transaction. |
| `idx_request_problem` | `request_id DESC` **where** `outcome <> 'SUCCESS'` | admin "recent problems" | A **partial index**: it holds only the rows that did not succeed (about 5% of the table), so it is small and exactly matches the query. |
| `customer_contact_key`, `app_user_username_key`, `app_user_customer_id_key`, `failed_transaction_transaction_id_key` (automatic) | | sign-up, login | Uniqueness rules: one customer per phone number, one login per username, one failure record per transaction. |

**Deliberately not indexed:**
- `status` and `transaction_type`: only 3 distinct values each, so an index would rarely be used and would still slow every insert.
- `created_at`: the daily report (report 3) reads every successful row anyway, so an index would not help it. If a report were
  limited to a date range, an index on `created_at` would be the next one to add.

**The cost:** every index is updated on each insert. A transaction inserts into `bank_transaction`, `transaction_audit` and
`transaction_request`, so each extra index makes the write path a little slower. That is why only indexes with a measured
use are kept. Performance under load is analysed in [PERFORMANCE.md](PERFORMANCE.md).

## 2. Before and after

"Before" = the same query with the five `idx_*` indexes dropped. Buffers are the 8 KB pages touched (a rough measure of work).

| # | Query | Before | After | Faster |
|---|---|---|---|---|
| 1 | 50 newest transactions of one account (source **or** destination) | Seq Scan, **4.519 ms**, 645 buffers, 48,549 rows read and thrown away | Bitmap Or over `idx_txn_source` and `idx_txn_dest`, **0.280 ms**, 39 buffers | about 16x |
| 2 | Audit row of a transaction | Seq Scan, **4.786 ms**, 515 buffers, 48,581 rows thrown away | Index Scan on `idx_audit_txn`, **0.089 ms**, 6 buffers | about 54x |
| 3 | Accounts of one customer | Seq Scan, **0.306 ms**, 163 buffers (all 1,000 rows read) | Index Scan on `idx_account_cust`, **0.048 ms**, 6 buffers | about 6x |
| 4 | 50 newest requests that did not succeed | Backward scan of the primary key, **0.405 ms**, 1,195 buffers (1,141 successful rows skipped) | Index Scan on `idx_request_problem`, **0.089 ms**, 50 buffers | about 4.5x |

### What the plans show

**How much to trust these numbers.** Query 1 was measured on an account with only 33 transactions, so the index was very selective. For one of the
hot accounts (about 1,300 transactions) it would read far more rows and the gain would be smaller; this was not measured, so the index helps mostly
quiet accounts. Each plan is a single run, not an average, and the "after" runs include cold reads (the new index pages were not yet in memory), so the
real gain once the cache is warm is, if anything, larger than shown. The history query measured here is the simplified form (source or destination, newest 50). The application's real history query has an extra condition on `status`
(failed incoming transfers are hidden from the destination's history); it was not measured separately, but it is applied to the rows the indexes already found. `sql/explain.sql`
picks its own account and transaction ids, so a reviewer who runs it will see somewhat different times; the plan shapes (Seq Scan versus Index Scan) are what matter.


1. **Query 1.** Before: PostgreSQL read all 48,582 rows to find 33. After: two small index lookups (13 rows from the source side, 20 from the destination side)
   combined with a `BitmapOr`, then 33 pages from the table. Because the query uses `OR`, the planner combines the two indexes and
   sorts the 33 rows; it cannot use the `id DESC` order inside each index. The `id DESC` part pays off for queries on one side only.
2. **Query 2.** The clearest win: a full scan of 48,581 rows became a direct lookup of one row. This grows with the table: the scan
   gets slower as the table grows, the index lookup barely changes.
3. **Query 3.** Small here only because there are just 1,000 accounts. It still shows the effect (all 1,000 rows read before, 1 lookup after),
   and the gap would widen with more accounts.
4. **Query 4.** Before, PostgreSQL walked the primary key backwards and skipped 1,141 successful rows to find 50 problem rows. The partial
   index contains only problem rows, so it reads exactly 50. This is the case where a partial index beats a normal one: the
   more of the table is successful, the more it saves.

**A note on the planning times.** The "after" runs show a planning time of 2 to 5 ms against 0.2 to 1 ms before. That is the first query
after creating the indexes loading the new index metadata into memory. It is a one-time cost, and execution time is what counts.

## 3. Other plans worth knowing

- **Duplicate check:** `SELECT ... WHERE transaction_id = ?` is answered by the unique index, one lookup.
- **Locking an account:** `SELECT ... FOR UPDATE WHERE id = ?` uses the primary key, so the row lock is taken on exactly one row.
- **Reports 1, 3, 4** read most of `bank_transaction` by design (they aggregate the whole table), so a sequential scan is the right plan for them
  and no index is added.