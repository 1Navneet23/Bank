# Design note

This note explains four decisions: where transactions begin and end, how rows are locked,
how repeated requests are made harmless, and how failures are recorded. Each section says
**what** was chosen and **why**. Diagrams are in [ARCHITECTURE.md](ARCHITECTURE.md).

## 1. Transaction boundaries

One money request runs in **one database transaction**. Everything that changes money commits
together or not at all:

- balance changes on the account(s)
- the `bank_transaction` row
- the `transaction_audit` row
- the `transaction_request` row for a successful request

Three classes split the work. They are separate Spring beans on purpose: Spring adds
transaction behaviour through a proxy, and a method that calls another method **in the same class**
bypasses that proxy, so the annotation would silently do nothing.

| Class | Transaction | Job |
|---|---|---|
| `TransactionService.execute` | `@Transactional` | validates, locks, checks duplicate and balance, moves the money |
| `TransactionProcessor` | none | calls `execute`, then decides the outcome after it has committed or rolled back |
| `FailureRecorder`, `RequestLogService` | `REQUIRES_NEW` | write the failure records in their own transaction |

**Why the processor has no transaction:** when `execute` throws, its transaction is rolled back
and its changes are gone. The failure still has to be written down, and it must survive the
rollback, so it is written by separate beans that open a **new** transaction. `SUCCESS` is
returned only after the commit, never before.

Outcome mapping:

| Exception | Status | Meaning |
|---|---|---|
| `BankException` (insufficient balance, account not found, duplicate id, invalid input, inactive account) | `REJECTED` | the request was refused for a business reason |
| `SystemFailureException` or any other runtime exception | `FAILED`, category `SYSTEM_FAILURE` | something broke; the caller sees only a generic message, details go to the log |

What is stored where:

| Outcome | `bank_transaction` | `failed_transaction` | `transaction_audit` | `transaction_request` |
|---|---|---|---|---|
| Success | yes | no | yes | yes |
| Insufficient balance, inactive account, system failure | yes (REJECTED or FAILED) | yes | yes | yes |
| Account not found, invalid transaction, duplicate id | no | no | no | yes |

`transaction_request` is the log of **everything that arrived**, including requests that never
touched an account, so every call can be traced.

## 2. Locking: why concurrent requests cannot corrupt balances

**Choice:** pessimistic row locks. Every account an operation touches is read with
`SELECT ... FOR UPDATE` (`@Lock(PESSIMISTIC_WRITE)`) inside the transaction, and the balance check
and update happen while the lock is held.

**Why not optimistic locking (a version column)?** The bank's hot rows are exactly the ones many
threads want at once. With versions, all but one of those threads would fail and retry, which
wastes work under contention. With a row lock they simply wait their turn and then succeed
or are refused on the true balance. The mandatory test (₹10,000 with ₹7,000 and ₹5,000 at the same time)
is the textbook case for a lock.

How this prevents each problem:

| Problem | How it is prevented |
|---|---|
| **Lost update** (two threads read 10,000, both write back) | The balance is read with `SELECT ... FOR UPDATE`. The second thread waits at that statement until the first has committed; under READ COMMITTED it then re-reads the newly committed balance, so it works from 3,000, not from the old 10,000. |
| **Negative balance** | The check `balance >= amount` is made after the lock is taken, on the value that cannot change until this transaction ends. The database also has `CHECK (balance >= 0)` as a last line of defence. |
| **Dirty or half-finished result** | All changes are one transaction. Other sessions see either the old state or the final state, never the middle (PostgreSQL default isolation hides uncommitted rows). |
| **Deadlock** | A transfer needs two locks. The ids are put in a `TreeSet<UUID>` and locked **in sorted order**, so A→B and B→A both lock the smaller id first. Two transactions can never each hold the lock the other needs. |

Two safety nets exist in addition:
- PostgreSQL detects a deadlock by itself and aborts one transaction, which would surface as `SYSTEM_FAILURE`. The load simulator reads the database's deadlock counter before and after each run and reports **0**.
- A request never waits forever for a lock: the connection setting `lock_timeout = 10s` makes a wait fail cleanly. (A JPA lock-timeout hint is not used, because PostgreSQL ignores it; the timeout comes from this session setting.)
  **Tested by hand:** one session held `SELECT ... FOR UPDATE` on an account (in pgAdmin) while a withdrawal for that account was sent. PostgreSQL cancelled the wait
  (`SQLState 55P03`, "canceling statement due to lock timeout") after **10,021 ms**, the caller received `500 SYSTEM_FAILURE` with a generic message, and the request was
  stored in `transaction_request` as `FAILED / SYSTEM_FAILURE`. The following `failed_transaction` row also needs the same locked account, so it waited another 10 seconds and was
  skipped, logged as `BOOKKEEPING_SKIPPED`; the whole call took about 20 seconds. Once the lock was released, the account worked normally again.

Evidence: `ConcurrentWithdrawalTest` repeats the ₹7,000 / ₹5,000 race many times and asserts that exactly one
succeeds and the balance is correct. `DeadLockTest` runs opposite transfers at the same time.
The simulator checks after every run that the total of all balances equals the starting total.

## 3. Idempotency: a repeated transaction id does nothing

The caller chooses a `transactionId` (at most 20 characters). The same id must never change money twice, even if
two copies arrive at the same instant. Two independent layers enforce this:

1. **Application check.** After the account locks are taken, the service looks for the id in `bank_transaction`
   and throws `DuplicateTransactionException` if it exists. The check is after the lock so two copies of the same
   request on the same account are serialized: the second one sees the first one's committed row.
2. **Database unique constraint** on `bank_transaction.transaction_id`. If two copies are on **different**
   accounts (so they do not block each other) and both pass the application check, the second insert fails with a
   constraint violation. The service converts that into `DuplicateTransactionException`, so the caller still gets
   `DUPLICATE_TRANSACTION`, not a raw database error.

Why both: the check gives a friendly early answer, the constraint is the guarantee that holds no matter what the application does.
`IdempotencyTest` sends the same id concurrently, and its log shows the constraint
(`bank_transaction_transaction_id_key`) catching a real race.

**Consequence:** an id that was stored in `bank_transaction` (success, insufficient balance, inactive account,
system failure) cannot be reused. A request refused before that point (invalid amount, unknown account) does not use up the id.
The web page creates a new id for every click, and disables its buttons while a request is running.

**Known limit:** a retry of an id that already succeeded answers `409 DUPLICATE_TRANSACTION` instead of repeating the original result, and an id reused with a different amount is refused the same way. No money moves in either case. Returning the original result when the request matches would be the next improvement. The REST API **requires** `transactionId`: if the server made one up, a retry could never be recognised as a retry.

## 4. Failures are visible and traceable

Every request produces exactly one `RESULT` log line with the transaction id (kept in the logging context so
every line of that request carries it), thread, operation, masked account ids, amount, status, category, reason and duration.
Levels: `DEBUG` for steps, `INFO` for success, `WARN` for refusals, `ERROR` for system failures (with the stack trace).
Account ids are masked to the last eight characters; passwords and tokens are never written.

If recording a failure itself fails, the error is logged and the caller still receives the original result:
the bookkeeping can never turn a refusal into a crash.
The same applies when the cause of the failure is a lock that is still held elsewhere: the request record is written, the `failed_transaction` row is skipped
and logged (`BOOKKEEPING_SKIPPED`), and the failure stays traceable through `transaction_request` and the log.

## 5. Security

- Passwords are stored as BCrypt hashes.
- Login (`POST /api/auth/login`) returns a **JWT** signed with HMAC-SHA256 and valid for 1 hour. It carries the username, role (`CUSTOMER` or `ADMIN`) and customer id. It holds no secret data, because the content of a JWT is readable by anyone; the signature only proves it was not changed.
- The server keeps no session. Every request is checked on its own: signature, expiry, then role rules (`/api/admin/**` and a few others are admin-only).
- **Ownership:** a customer's token carries their customer id. Every account endpoint compares it with the owner of the account and answers 403 otherwise (an unknown account id gets the same 403, so ids cannot be probed). Hiding links in the page is only convenience; the server is what protects the data.
- CSRF protection is switched off because the token travels in a header, not in a cookie the browser would send by itself.

- **Admins cannot move money.** Deposit, withdraw and transfer require the owning customer; an admin token gets 403. Admins read and manage status only.
- **Status changes are restricted and logged.** An admin can only switch an account between ACTIVE and FROZEN, so one click cannot clear `KYC_INCOMPLETE` or `INACTIVE`. Each change logs the admin's username, the account and the old and new status.

Known limits: tokens cannot be revoked before they expire; the signing key lives in a local properties file; there is no limit on login attempts.

## 6. Index choices

Five indexes were added on top of the ones PostgreSQL creates for primary and unique keys: `account(cust_id)`,
`bank_transaction(source_id, id DESC)`, `bank_transaction(destination_id, id DESC)`, `transaction_audit(transaction_id)` and a partial index on
`transaction_request(request_id DESC) WHERE outcome <> 'SUCCESS'`. Each one serves a query the application really runs, and the
`EXPLAIN ANALYZE` results show a 4x to 54x improvement on 48,000 rows. Reasons, the indexes deliberately left out, and the full before/after
plans are in [INDEXES.md](INDEXES.md); the queries are in `sql/explain.sql`. Performance under load is analysed in [PERFORMANCE.md](PERFORMANCE.md).
 