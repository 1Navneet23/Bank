# Architecture

This page shows how the system is built: the parts, how a money request travels through them,
what is stored where, and how the load simulator reuses the same code.
Diagrams are written in Mermaid, which GitHub and IntelliJ (Markdown preview) draw directly.
Reasons for the main decisions are in [DESIGN.md](DESIGN.md); the tables are in [ER.md](ER.md).

## 1. Big picture

```mermaid
flowchart LR
    subgraph Clients
        WEB["Web pages<br/>login, customer, admin<br/>(HTML + JS)"]
        API["API clients<br/>(Postman, curl)"]
        SIM["Load simulator<br/>(profile: simulate)"]
    end

    subgraph App["Spring Boot application (port 8081)"]
        SEC["Security filter<br/>JWT check + role rules"]
        CTRL["BankController<br/>ApiExceptionHandler"]
        SVC["Service layer"]
        REPO["Repositories<br/>(Spring Data JPA)"]
        POOL["HikariCP<br/>connection pool"]
    end

    DB[("PostgreSQL 18")]

    WEB -->|"HTTP + Bearer token"| SEC
    API -->|"HTTP + Bearer token"| SEC
    SEC --> CTRL --> SVC --> REPO --> POOL --> DB
    SIM -->|"worker threads call<br/>the processor directly"| SVC
```

The simulator skips the web layer and calls the same `TransactionProcessor` the REST API uses,
so the performance numbers measure the real money logic.

## 2. Layers and what each one does

```mermaid
flowchart TB
    subgraph L1["Web layer"]
        BC["BankController<br/>maps HTTP to calls, checks ownership"]
        AEH["ApiExceptionHandler<br/>errors to JSON with status code"]
        SC["SecurityConfig<br/>JWT decoder and encoder, role rules, admin seed"]
    end

    subgraph L2["Service layer"]
        AS["AccountService<br/>open account, freeze or activate, deposit, withdraw, transfer"]
        AU["AuthService<br/>register, login (issues JWT)"]
        QS["QueryService<br/>read-only views and admin reports"]
        TP["TransactionProcessor<br/>no transaction: decides the outcome"]
        TS["TransactionService<br/>@Transactional: validates, locks, moves money"]
        FR["FailureRecorder<br/>own transaction: stores failures"]
        RL["RequestLogService<br/>own transaction: logs every refused request"]
    end

    subgraph L3["Data layer"]
        R1["AccountRepository<br/>(row lock query)"]
        R2["BankTransactionRepository"]
        R3["TransactionAuditRepository"]
        R4["FailedTransactionRepository"]
        R5["TransactionRequestRepository"]
        R6["CustomerRepository<br/>AppUserRepository"]
    end

    BC --> AS
    BC --> AU
    BC --> QS
    AS --> TP
    AU --> AS
    TP --> TS
    TP --> FR
    TP --> RL
    TS --> R1
    TS --> R2
    TS --> R3
    TS --> R5
    FR --> R1
    FR --> R2
    FR --> R3
    FR --> R4
    RL --> R5
    QS --> R1
    QS --> R2
    QS --> R5
    QS --> R6
    AS --> R6
    AU --> R6
```

| Package | Main classes | Responsibility |
|---|---|---|
| `controllers` | `BankController`, `ApiExceptionHandler` | REST endpoints, ownership checks, error-to-JSON |
| `config` | `SecurityConfig` | JWT, roles, BCrypt, admin login created on first start |
| `services` | `TransactionService`, `TransactionProcessor`, `FailureRecorder`, `RequestLogService`, `AccountService`, `AuthService`, `QueryService` | business rules and transaction boundaries |
| `repositories` | `AccountRepository` and five more | database access, including `SELECT ... FOR UPDATE` |
| `entities` | `Account`, `BankTransaction`, ... and the enums | JPA mapping |
| `dto` | `Api`, `TxnRequest`, `TxnResult` | request and response records |
| `exceptions` | `BankException` and five subclasses | business errors, each with an `ErrorCategory` |
| `executions` | `TransactionExecutor`, `RunList` | bounded worker pool used by the simulator |
| `simulation` | `SimulationRunner`, `WorkloadGenerator`, `DataSeeder`, `DbSampler` | performance test (profile `simulate` only) |
| `util` | `LogMask` | masks account ids in logs |

## 3. Life of one money request

A withdrawal from a customer's own account, shown for success and for a refusal.

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant S as Security filter
    participant B as BankController
    participant A as AccountService
    participant P as TransactionProcessor
    participant T as TransactionService
    participant F as FailureRecorder and RequestLogService
    participant D as PostgreSQL

    C->>S: POST /api/accounts/{id}/withdraw + token
    S->>B: token valid, role known
    B->>B: requireMoneyAccess (customer, owns account), requireId
    B->>A: withdraw(transactionId, id, amount)
    A->>P: handle(TxnRequest)
    P->>T: execute(request)
    activate T
    T->>T: validate input
    T->>D: BEGIN, SELECT account FOR UPDATE (sorted order)
    T->>D: duplicate check on transaction_id
    T->>T: account active? balance enough?
    alt all checks pass
        T->>D: insert bank_transaction, update balances
        T->>D: insert transaction_audit, transaction_request
        T->>D: COMMIT
        T-->>P: returns normally
        P-->>B: SUCCESS
        B-->>C: 201 + result
    else a rule fails (BankException) or something breaks
        T->>D: ROLLBACK (nothing changed)
        T-->>P: throws exception
        deactivate T
        P->>F: record in a NEW transaction
        F->>D: transaction_request, plus failed_transaction and audit when stored
        P-->>B: REJECTED or FAILED + category + reason
        B-->>C: 4xx or 500 + result
    end
```

Key points:
- **Success is returned only after the commit.**
- The processor has no transaction of its own. Failure records are written by other beans in a **new** transaction, so they survive the rollback.
- If recording a failure fails, the error is logged and the caller still gets the original result.

## 4. How outcomes map to answers

```mermaid
flowchart TD
    X["TransactionService.execute"] -->|"returns"| OK["SUCCESS<br/>HTTP 201"]
    X -->|"InvalidTransactionException"| R1["REJECTED, INVALID_TRANSACTION<br/>HTTP 400"]
    X -->|"AccountNotFoundException"| R2["REJECTED, ACCOUNT_NOT_FOUND<br/>HTTP 404"]
    X -->|"DuplicateTransactionException"| R3["REJECTED, DUPLICATE_TRANSACTION<br/>HTTP 409"]
    X -->|"InsufficientBalanceException<br/>AccountInactiveException"| R4["REJECTED<br/>HTTP 422"]
    X -->|"SystemFailureException<br/>any other RuntimeException"| F1["FAILED, SYSTEM_FAILURE<br/>HTTP 500<br/>generic message, details only in log"]
```

| Outcome | `bank_transaction` | `failed_transaction` | `transaction_audit` | `transaction_request` |
|---|---|---|---|---|
| Success | yes | no | yes | yes |
| Insufficient balance, inactive account, system failure | yes | yes | yes | yes |
| Account not found, invalid transaction, duplicate id | no | no | no | yes |

## 5. Concurrency design

```mermaid
flowchart LR
    subgraph Pool["Worker threads (1, 5, 10 or 20)"]
        W1["worker 1"]
        W2["worker 2"]
        WN["worker N"]
    end

    Q["Bounded queue<br/>capacity 1000<br/>submitter waits when full"]
    HP["HikariCP<br/>10 connections (app)<br/>25 (simulator)"]

    subgraph PG["PostgreSQL"]
        LK["Row locks on account rows<br/>lock_timeout 10 s"]
        UQ["UNIQUE bank_transaction.transaction_id"]
        CK["CHECK balance >= 0"]
    end

    Q --> W1
    Q --> W2
    Q --> WN
    W1 --> HP
    W2 --> HP
    WN --> HP
    HP --> LK
    LK --> UQ
    UQ --> CK
```

| Protection | Where | What it stops |
|---|---|---|
| Pessimistic row lock (`FOR UPDATE`) | `AccountRepository.findByIdForUpdate` | lost updates, overdraft under concurrency |
| Locks taken in sorted id order | `TransactionService.lockAccounts` (`TreeSet`) | deadlocks between opposite transfers |
| Application duplicate check | `TransactionService.execute` | double processing of an id |
| Unique constraint on `transaction_id` | database | double processing when the check races |
| `CHECK (balance >= 0)` | database | a negative balance, even after a bug |
| `lock_timeout = 10s` | Hikari `connection-init-sql` | waiting forever for a lock |

## 6. Security

```mermaid
flowchart LR
    L["POST /api/auth/login"] -->|"username + password"| AU["AuthService<br/>BCrypt check"]
    AU -->|"JWT: subject, role, customerId<br/>HS256, valid 1 hour"| T["Token in sessionStorage"]
    T -->|"Authorization: Bearer"| F["Resource-server filter<br/>signature + expiry"]
    F --> RULES{"Role rules"}
    RULES -->|"/api/admin/**<br/>status change, create account<br/>by-contact"| ADM["ADMIN only"]
    RULES -->|"other /api/**"| AUTH["any logged-in user"]
    AUTH --> OWN["Controller ownership check<br/>customerId in token = account owner"]
```

- Customers read and move money only on their own accounts. A missing account and someone else's account both answer 403.
- Admins read everything and switch accounts between ACTIVE and FROZEN. They **cannot** deposit, withdraw or transfer.
- Passwords are BCrypt hashes. Secrets (database password, JWT key, admin password) come from `secrets.properties`, which is not committed.

## 7. Load simulator (profile `simulate`)

```mermaid
flowchart TD
    A["SimulationRunner"] --> B["DataSeeder.seedAccounts<br/>1,000 accounts"]
    B --> C["WorkloadGenerator<br/>50,000 requests, seed 42"]
    C --> D["Warm-up run<br/>2,000 requests, 5 threads, not recorded"]
    D --> E{"for each thread count<br/>1, 5, 10, 20"}
    E --> F["DataSeeder.reset<br/>same starting state"]
    F --> G["DbSampler.start<br/>samples pg_stat_activity"]
    G --> H["TransactionExecutor.run<br/>bounded pool, TransactionProcessor.process"]
    H --> I["DbSampler.stop<br/>waits + deadlock count"]
    I --> J["Checks: money conserved,<br/>no negative balance,<br/>row counts match"]
    J --> E
    J --> K["performance-results.md"]
```

The workload deliberately includes repeated ids, negative amounts, oversized withdrawals and "hot" accounts,
so every outcome and the lock contention are exercised.

## 8. Front end

Plain HTML, CSS and JavaScript in `src/main/resources/static`, served by the same application.

| Page | Used by | Calls |
|---|---|---|
| `login.html` | everyone | `/api/auth/login`, `/api/auth/register` |
| `customer.html` | customers | `/api/me/accounts`, `/api/accounts/{id}`, deposit, withdraw, transfer, history |
| `admin.html` | admin | `/api/admin/summary`, `/api/admin/accounts`, `/api/admin/problems`, status change |
| `common.js` | all pages | token handling, `fetch` wrapper, HTML escaping |

Hiding buttons in the page is only convenience. Every rule is enforced again on the server.

## 9. Technology

| Area | Choice |
|---|---|
| Language, build | Java 17+, Maven (wrapper included) |
| Framework | Spring Boot, Spring Data JPA (Hibernate), Spring Security (JWT resource server) |
| Database | PostgreSQL 18 (`uuidv7()`), schema from `sql/schema.sql`, `ddl-auto=validate` |
| Connection pool | HikariCP |
| Logging | SLF4J + Logback, `key=value` lines, account ids masked, transaction id in MDC |
| Tests | JUnit 5, Mockito, Spring Boot Test against a real PostgreSQL test database |
