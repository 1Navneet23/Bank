# Entity relationship diagram

Drawn from `sql/schema.sql`. PK = primary key, FK = foreign key, UK = unique.
The diagram is written in Mermaid, which GitHub and IntelliJ (Markdown preview) draw directly.

```mermaid
erDiagram
    customer ||--o{ account : "owns (cust_id)"
    customer ||--o| app_user : "logs in as (customer_id)"
    account ||--o{ bank_transaction : "is the source of (source_id)"
    account ||--o{ bank_transaction : "is the destination of (destination_id)"
    bank_transaction ||--o{ transaction_audit : "is audited by"
    bank_transaction ||--o| failed_transaction : "may have a failure record"

    customer {
        bigint customer_id PK
        varchar name
        varchar contact UK "10-digit mobile, starts with 6-9"
    }

    account {
        uuid id PK
        bigint cust_id FK
        numeric balance "never below 0"
        varchar status "ACTIVE, FROZEN, INACTIVE, KYC_INCOMPLETE"
    }

    bank_transaction {
        bigint id PK
        varchar transaction_id UK "caller-supplied, max 20 chars"
        varchar transaction_type "DEPOSIT, WITHDRAWAL, TRANSFER"
        numeric amount "greater than 0"
        varchar status "SUCCESS, FAILED, REJECTED"
        timestamptz created_at
        uuid source_id FK "null for a deposit"
        uuid destination_id FK "null for a withdrawal"
    }

    transaction_audit {
        bigint audit_id PK
        varchar transaction_id FK
        timestamptz processed_at
        varchar thread_name
        bigint duration "milliseconds"
    }

    failed_transaction {
        bigint failed_id PK
        varchar transaction_id FK, UK
        varchar error_category
        varchar reason
    }

    transaction_request {
        bigint request_id PK
        varchar transaction_id "no foreign key: log of everything received"
        varchar transaction_type
        varchar source_account "text, as received"
        varchar destination_account "text, as received"
        numeric amount
        varchar outcome "SUCCESS, FAILED, REJECTED"
        varchar error_category
        varchar reason
        timestamptz received_at
    }

    app_user {
        bigint user_id PK
        varchar username UK
        varchar password_hash "BCrypt"
        varchar role "CUSTOMER or ADMIN"
        bigint customer_id FK, UK "null for the admin"
    }
```

## How to read it

- **A customer owns accounts.** One customer can have several accounts. `account.balance` has a database
  `CHECK (balance >= 0)`, so even a bug in the application could not store a negative balance.
- **A transaction has up to two accounts.** A deposit has only a destination, a withdrawal only a source,
  a transfer has both and they must differ (`chk_txn_accounts`).
- **`bank_transaction.transaction_id` is unique.** This is the database half of idempotency: the same id can never be stored twice.
- **`transaction_audit` and `failed_transaction` hang off `bank_transaction`** by the transaction id. Only requests that reached the money logic
  and were stored have them.
- **`transaction_request` has no foreign keys on purpose.** It is the log of everything that arrived, including requests with an unknown account,
  a bad amount or a repeated id, which have no matching account or transaction row. The account columns are plain text for the same reason.
- **`app_user` is separate from the banking tables.** It holds the login (username, BCrypt hash, role) and, for customers, the link to their `customer` row.
  The admin has no customer.