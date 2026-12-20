# Multi-Threaded Banking Transaction Processing System

A small banking back end and web front end. It processes deposits, withdrawals and transfers
safely when many requests arrive at the same time: no lost updates, no negative balances,
no double processing of a repeated transaction id.

- **Back end:** Java 17, Spring Boot 4.2, Spring Data JPA (Hibernate), PostgreSQL, SLF4J + Logback, Spring Security with JWT
- **Front end:** plain HTML, CSS and JavaScript served by the same application (no build step)
- **Tests:** JUnit 5, Mockito, Spring Boot Test (service, concurrency and rollback tests against a real PostgreSQL database)
- **Load simulator:** replays 50,000 requests with 1, 5, 10 and 20 worker threads and writes a results table

More detail: [design note](docs/DESIGN.md), [architecture and diagrams](docs/ARCHITECTURE.md), [ER diagram](docs/ER.md),
[index choices and EXPLAIN ANALYZE](docs/INDEXES.md), [performance analysis](docs/PERFORMANCE.md), [sample logs](docs/SAMPLE_LOGS.md).

---

## 1. What you need

| Tool | Version |
|---|---|
| Java (JDK) | 17 or newer |
| PostgreSQL | **18** (the schema uses the built-in `uuidv7()` function, new in version 18) |
| Git | any |

Maven is **not** needed: the project includes the Maven wrapper (`mvnw`).

## 2. Setup (about 10 minutes)

### 2.1 Get the code
```
git clone <repository-url>
cd Bank
```

### 2.2 Create the databases
Two databases are used. The tests wipe the data in the test database, so keep them separate.

| Purpose | Database | Notes |
|---|---|---|
| The application | `postgres` (or any name you choose) | the examples below use the default `postgres` |
| The automated tests | `Bank_Test` | the capital letters matter |

Create the test database (psql, or the pgAdmin Query Tool):
```sql
CREATE DATABASE "Bank_Test";
```

### 2.3 Create the tables
Run `sql/schema.sql` in **both** databases. It creates the tables, keys, constraints and indexes.
It first **drops** any existing tables with those names, so run it on an empty database only.

```
psql -U postgres -d postgres  -f sql/schema.sql
psql -U postgres -d Bank_Test -f sql/schema.sql
```
(pgAdmin: open the Query Tool on each database, open the file, press Run.)

Optional: `sql/seed.sql` adds 2 customers, 2 accounts and 4 transactions so you can try the reports straight away.
Load it into the application database only (never `Bank_Test`), once, before using the application.
The seeded customers have **no login**: to sign in, use **Sign up** on the login page, or the `admin` login.

The application never creates tables by itself (`ddl-auto=validate`); it only checks that
the tables match the code and refuses to start otherwise.

### 2.4 Local settings
`src/main/resources/application.properties` is committed and holds no secrets. The secrets live in a file
called `secrets.properties` in the **project root** (next to `pom.xml`). It is in `.gitignore` and is loaded
automatically (`spring.config.import=optional:file:./secrets.properties`). Create it from the example:
```
copy secrets.properties.example secrets.properties      (Windows)
cp   secrets.properties.example secrets.properties      (Linux, macOS)
```
Edit the new file and set three values:
```
spring.datasource.password=<your PostgreSQL password>
bank.jwt.secret=<random text, at least 32 characters>
bank.admin.password=<password for the admin login>
```
Start the application from the project root, because the file is looked up as `./secrets.properties`.
If the database is not called `postgres` or the user is not `postgres`, change `spring.datasource.url` and
`spring.datasource.username` in `application.properties`.

Connection pool: the application uses a pool of **10** connections (`spring.datasource.hikari.maximum-pool-size`).
The simulator profile raises it to **25** so that 20 worker threads never wait for a connection.

The tests read `src/test/resources/application-test.properties` (database `.../Bank_Test`) and also need
`secrets.properties` in the project root for the database password and the JWT secret, so create it (above)
**before** running `./mvnw test`. Check that the URL and user in `application-test.properties` match your PostgreSQL.

### 2.5 Run it
```
./mvnw spring-boot:run          (Linux, macOS)
.\mvnw spring-boot:run          (Windows PowerShell)
```
Open **http://localhost:8081/**.

On the first start the application creates a login `admin` with the password from
`bank.admin.password`.

## 3. Using the application

| Who | How | What they can do |
|---|---|---|
| New customer | **Sign up** on the login page | Gets a login and a first account with balance 0 |
| Customer | Log in | See their own accounts, open another account, deposit, withdraw, transfer to any account id, see their history |
| Admin | Log in as `admin` | Bank summary, all accounts, freeze or unfreeze an account, list of recent rejected and failed requests. An admin **cannot** deposit, withdraw or transfer for a customer |

A customer can never read or change another customer's account (checked on the server, not just hidden in the page).
Every action returns a status (`SUCCESS`, `REJECTED` or `FAILED`) with a category and a reason.

## 4. Tests

```
./mvnw test
```
This runs against the `Bank_Test` database and **wipes the data in it**. The required scenarios are covered:

| Requirement | Test class |
|---|---|
| ₹10,000 account, concurrent ₹7,000 and ₹5,000 withdrawals: never both succeed, repeated many times | `ConcurrentWithdrawalTest` |
| Opposite transfers at the same time: no deadlock, money conserved | `DeadLockTest` |
| Same transaction id sent concurrently: one effect only (application check and database unique constraint) | `IdempotencyTest` |
| A failure rolls everything back | `RollbackTest` |
| Failed and rejected requests leave a status, reason and audit trail | `AuditTrailTest` |
| Business rules and outcome mapping | `TransactionServiceTest`, `TransactionProcessorTest` |

## 5. Performance simulator

Replays 50,000 requests (seed 42, 1,000 accounts) with 1, 5, 10 and 20 worker threads.
Every run starts from the same data, and after every run the program checks that the total
money in the bank did not change.

```
./mvnw spring-boot:run -Dspring-boot.run.profiles=simulate         (Linux, macOS)
.\mvnw spring-boot:run "-Dspring-boot.run.profiles=simulate"       (Windows PowerShell)
```
> **Warning:** the simulator empties the application tables (customers, accounts, transactions
> and logins) of the database in `application.properties`. Run it on a development database only.
> Start the normal application afterwards to recreate the `admin` login.

It prints a table and writes it to `performance-results.md` in the project folder (replaced on every run).
Settings (including the connection pool of 25) are in `src/main/resources/application-simulate.properties`.
Results and analysis: [docs/PERFORMANCE.md](docs/PERFORMANCE.md).

## 6. SQL files and reports

| File | Content |
|---|---|
| `sql/schema.sql` | tables, keys, check and unique constraints, indexes (drops and recreates everything) |
| `sql/seed.sql` | small consistent sample data |
| `sql/reports.sql` | the five reports: top 10 accounts by volume, failed requests by reason, daily amount by type, accounts with more than N transactions, full history of a customer |
| `sql/safe_transfer.sql` | the transfer rules written in plain SQL (lock both accounts in sorted order, check, update, record), with a four-case demo: success, duplicate, insufficient balance, invalid amount |
| `sql/explain.sql` | the `EXPLAIN (ANALYZE, BUFFERS)` queries; results before and after the indexes are in [docs/INDEXES.md](docs/INDEXES.md) |

Entity relationship diagram: [docs/ER.md](docs/ER.md).

## 7. REST API

All paths start with `/api`. Send `Authorization: Bearer <token>` except for the two `auth` calls.

| Method and path | Who | Purpose |
|---|---|---|
| `POST /auth/register` | anyone | Create customer, first account and login |
| `POST /auth/login` | anyone | Returns `{token, role}`; the token lasts 1 hour |
| `GET /me/accounts` | customer | My accounts |
| `POST /me/accounts` | customer | Open another account for myself |
| `GET /accounts/{id}` | owner or admin | One account |
| `GET /accounts/{id}/transactions` | owner or admin | 50 newest transactions |
| `POST /accounts/{id}/deposit` | owner only | Body `{transactionId, amount}` |
| `POST /accounts/{id}/withdraw` | owner only | Body `{transactionId, amount}` |
| `POST /accounts/{id}/transfer` | owner only | Body `{transactionId, toAccountId, amount}` (the `{id}` is the source) |
| `PATCH /accounts/{id}/status` | admin | Body `{status}`: only ACTIVE or FROZEN, and only for an account that is currently one of the two |
| `POST /accounts` | admin | Open a customer and account without a login |
| `GET /accounts/by-contact/{phone}` | admin | Find accounts by phone number |
| `GET /admin/accounts?page=` | admin | All accounts, 50 per page |
| `GET /admin/problems` | admin | 50 latest rejected or failed requests |
| `GET /admin/summary` | admin | Counts, total balance, problems by category |

Money endpoints answer with `{transactionId, status, category, reason}` and an HTTP code:
`201` success, `400` invalid transaction, `404` account not found, `409` duplicate transaction id,
`422` insufficient balance or inactive account, `500` system failure.

`transactionId` is **required**, chosen by the caller (at most 20 characters). Sending the same id again never
moves money twice: it answers `409 DUPLICATE_TRANSACTION`.

## 8. Project layout

```
src/main/java/com/navneet/Bank
├── controllers   REST endpoints and error-to-JSON handling
├── services      TransactionService (the money logic), TransactionProcessor (outcome + failure recording),
│                 FailureRecorder, RequestLogService, AccountService, QueryService, AuthService
├── repositories  Spring Data JPA interfaces (includes the row-locking query)
├── entities      JPA entities and enums
├── dto           request and response records
├── exceptions    InsufficientBalance, AccountNotFound, DuplicateTransaction, InvalidTransaction, ...
├── executions    worker-pool runner used by the simulator
├── simulation    seeding, workload generation, database sampling (profile "simulate" only)
├── config        security configuration (JWT, roles, password hashing)
└── util          log masking
src/main/resources/static     the web pages
sql/                          schema (with indexes), seed data, reports, EXPLAIN ANALYZE queries
docs/                         design note, architecture, ER diagram, index analysis, performance analysis, sample logs
```

## 9. Logs

Written to the console and to `logs/bank.log` (rolling files). One line per event, `key=value` style:

```
2026-12-14T20:50:52.171 level=INFO  thread=pool-2-thread-3 txnId=T1abc logger=c.n.B.s.TransactionProcessor event=RESULT status=SUCCESS op=TRANSFER source=****1c8267c7 destination=****6d9e0a41 amount=250.00 durationMs=12
```
Each line has the timestamp, level, thread, transaction id, operation, result, duration, and
for failures the error category and reason. Account ids are masked (only the last 8 characters are kept);
passwords, tokens and full account numbers are never logged.

Real sample lines for every kind of outcome (success, each rejection, a system failure, a status change) are in
[docs/SAMPLE_LOGS.md](docs/SAMPLE_LOGS.md). They were copied from `logs/bank.log` with the level set to `DEBUG`
(`logging.level.com.navneet.Bank=DEBUG`); the default level is `INFO`.

## 10. Assumptions and limits

- Amounts are `NUMERIC(15,2)` in the database and `BigDecimal` in Java. One currency only.
- **A used transaction id cannot be reused.** After a request that reaches the money logic and is
  stored (success, insufficient balance, inactive account, system failure) the same id answers
  `409 DUPLICATE_TRANSACTION`. Requests rejected before that point (invalid amount, unknown account)
  do not consume the id.
- A lock wait is limited to 10 seconds (`lock_timeout`); after that the request fails cleanly and the caller may retry with a new id.
- JWT tokens last 1 hour and cannot be revoked before then (logging out only deletes the token in the browser).
- The login page keeps the token in `sessionStorage`; all text coming from the server is escaped before it is shown.
- Sign-up creates the first account; a customer opens more with **Open another account**.
- Admins can read everything and freeze or unfreeze accounts (ACTIVE and FROZEN only) but **cannot move money**; every status change is logged with the admin's username.
- `transactionId` must be sent by the caller. A retry of an id that already succeeded answers `409 DUPLICATE_TRANSACTION`, not the original result (no money moves twice either way).
- There is no limit on login attempts.
- Transaction ids are unique across the whole bank, as the assignment asks. As a result, a client can learn that an id is already taken, so callers should choose ids that are hard to guess. The web page builds its ids from the clock plus four random characters, so they are unique but not secret.
- A transfer refused because the destination is not active says so, which tells the sender that account's status.
- Names longer than 100 characters are refused with 400.

## 11. Troubleshooting

| Message | Cause and fix |
|---|---|
| `password authentication failed` | Wrong user in `application.properties`, or wrong or missing `spring.datasource.password` in `secrets.properties` (or in `application-test.properties` for tests). A missing `secrets.properties` shows up as this error |
| `Schema-validation: missing table` | `sql/schema.sql` was not run in that database (remember `Bank_Test` too) |
| `function uuidv7() does not exist` | PostgreSQL older than 18; the schema needs version 18 |
| `too many clients already` | Many test contexts plus a large pool; lower `maximum-pool-size` or raise `max_connections` in PostgreSQL |
| `Could not resolve placeholder 'bank.jwt.secret'` | `secrets.properties` is missing, is not in the project root, or lacks that key. Start the application from the project root |
| Page shows a login popup or all requests fail with 401 | Token expired (1 hour): log in again |
| Simulator starts a web server and never ends | The `simulate` profile is not active; check the quotes around `-Dspring-boot.run.profiles=simulate` |