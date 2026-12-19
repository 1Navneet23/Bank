-- =========================================
-- DROP TABLES (DEPENDENCY ORDER)
-- =========================================

DROP TABLE IF EXISTS app_user;
DROP TABLE IF EXISTS transaction_request;
DROP TABLE IF EXISTS failed_transaction;
DROP TABLE IF EXISTS transaction_audit;
DROP TABLE IF EXISTS bank_transaction;
DROP TABLE IF EXISTS account;
DROP TABLE IF EXISTS customer;


-- =========================================
-- CUSTOMER
-- =========================================

CREATE TABLE customer (
                          customer_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                          name        VARCHAR(100) NOT NULL,
                          contact     VARCHAR(15) NOT NULL UNIQUE,

                          CONSTRAINT chk_customer_contact
                              CHECK (contact ~ '^[6-9][0-9]{9}$')
    );


-- =========================================
-- ACCOUNT
-- =========================================

CREATE TABLE account (
                         id       UUID PRIMARY KEY DEFAULT uuidv7(),
                         cust_id  BIGINT NOT NULL,
                         balance  NUMERIC(15,2) NOT NULL DEFAULT 0.00,
                         status   VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',

                         CONSTRAINT fk_account_customer
                             FOREIGN KEY (cust_id)
                                 REFERENCES customer(customer_id)
                                 ON DELETE RESTRICT,

                         CONSTRAINT chk_account_balance
                             CHECK (balance >= 0),

                         CONSTRAINT chk_account_status
                             CHECK (status IN (
                                               'ACTIVE',
                                               'FROZEN',
                                               'INACTIVE',
                                               'KYC_INCOMPLETE'
                                 ))
);


-- =========================================
-- BANK TRANSACTION
-- =========================================

CREATE TABLE bank_transaction (
                                  id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                  transaction_id   VARCHAR(20) NOT NULL UNIQUE,
                                  transaction_type VARCHAR(10) NOT NULL,
                                  amount           NUMERIC(15,2) NOT NULL,
                                  status           VARCHAR(10) NOT NULL,
                                  created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),

                                  source_id        UUID,
                                  destination_id   UUID,

                                  CONSTRAINT fk_txn_source
                                      FOREIGN KEY (source_id)
                                          REFERENCES account(id)
                                          ON DELETE RESTRICT,

                                  CONSTRAINT fk_txn_destination
                                      FOREIGN KEY (destination_id)
                                          REFERENCES account(id)
                                          ON DELETE RESTRICT,

                                  CONSTRAINT chk_txn_amount
                                      CHECK (amount > 0),

                                  CONSTRAINT chk_txn_type
                                      CHECK (transaction_type IN (
                                                                  'DEPOSIT',
                                                                  'WITHDRAWAL',
                                                                  'TRANSFER'
                                          )),

                                  CONSTRAINT chk_txn_status
                                      CHECK (status IN (
                                                        'SUCCESS',
                                                        'FAILED',
                                                        'REJECTED'
                                          )),

                                  CONSTRAINT chk_txn_accounts
                                      CHECK (
                                          (
                                              transaction_type = 'DEPOSIT'
                                                  AND source_id IS NULL
                                                  AND destination_id IS NOT NULL
                                              )
                                              OR
                                          (
                                              transaction_type = 'WITHDRAWAL'
                                                  AND source_id IS NOT NULL
                                                  AND destination_id IS NULL
                                              )
                                              OR
                                          (
                                              transaction_type = 'TRANSFER'
                                                  AND source_id IS NOT NULL
                                                  AND destination_id IS NOT NULL
                                                  AND source_id <> destination_id
                                              )
                                          )
);


-- =========================================
-- TRANSACTION AUDIT
-- =========================================

CREATE TABLE transaction_audit (
                                   audit_id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                   transaction_id VARCHAR(20) NOT NULL,
                                   processed_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
                                   thread_name    VARCHAR(100) NOT NULL,
                                   duration       BIGINT NOT NULL,

                                   CONSTRAINT fk_audit_transaction
                                       FOREIGN KEY (transaction_id)
                                           REFERENCES bank_transaction(transaction_id)
                                           ON DELETE RESTRICT,

                                   CONSTRAINT chk_audit_duration
                                       CHECK (duration >= 0)
);


-- =========================================
-- FAILED TRANSACTION
-- =========================================

CREATE TABLE failed_transaction (
                                    failed_id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                    transaction_id VARCHAR(20) NOT NULL UNIQUE,
                                    error_category VARCHAR(50) NOT NULL,
                                    reason         VARCHAR(255) NOT NULL,

                                    CONSTRAINT fk_failed_transaction
                                        FOREIGN KEY (transaction_id)
                                            REFERENCES bank_transaction(transaction_id)
                                            ON DELETE RESTRICT,

                                    CONSTRAINT chk_error_category
                                        CHECK (error_category IN (
                                                                  'INSUFFICIENT_BALANCE',
                                                                  'ACCOUNT_NOT_FOUND',
                                                                  'DUPLICATE_TRANSACTION',
                                                                  'INVALID_TRANSACTION',
                                                                  'ACCOUNT_INACTIVE',
                                                                  'SYSTEM_FAILURE'
                                            ))
);


-- =========================================
-- TRANSACTION REQUEST
-- =========================================

CREATE TABLE transaction_request (
                                     request_id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                     transaction_id      VARCHAR(50),
                                     transaction_type    VARCHAR(30),
                                     source_account      VARCHAR(50),
                                     destination_account VARCHAR(50),
                                     amount              NUMERIC(15,2),

                                     outcome             VARCHAR(10) NOT NULL,
                                     error_category      VARCHAR(50),
                                     reason              VARCHAR(255),

                                     received_at         TIMESTAMPTZ NOT NULL DEFAULT now(),

                                     CONSTRAINT chk_request_category
                                         CHECK (
                                             error_category IS NULL
                                                 OR error_category IN (
                                                                       'INSUFFICIENT_BALANCE',
                                                                       'ACCOUNT_NOT_FOUND',
                                                                       'DUPLICATE_TRANSACTION',
                                                                       'INVALID_TRANSACTION',
                                                                       'ACCOUNT_INACTIVE',
                                                                       'SYSTEM_FAILURE'
                                                 )
                                             ),

                                     CONSTRAINT chk_request_outcome
                                         CHECK (outcome IN (
                                                            'SUCCESS',
                                                            'FAILED',
                                                            'REJECTED'
                                             ))
);


-- =========================================
-- APPLICATION USER
-- =========================================

CREATE TABLE app_user (
                          user_id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                          username      VARCHAR(50) NOT NULL UNIQUE,
                          password_hash VARCHAR(100) NOT NULL,
                          role          VARCHAR(10) NOT NULL,

                          customer_id   BIGINT UNIQUE,

                          CONSTRAINT chk_user_role
                              CHECK (role IN ('CUSTOMER', 'ADMIN')),

                          CONSTRAINT fk_user_customer
                              FOREIGN KEY (customer_id)
                                  REFERENCES customer(customer_id)
);


-- =========================================
-- ACCOUNT INDEXES
-- =========================================

CREATE INDEX idx_account_cust
    ON account(cust_id);


-- =========================================
-- BANK TRANSACTION INDEXES
-- =========================================

CREATE INDEX idx_txn_source
    ON bank_transaction(source_id, id DESC);

CREATE INDEX idx_txn_dest
    ON bank_transaction(destination_id, id DESC);


-- =========================================
-- TRANSACTION AUDIT INDEX
-- =========================================

CREATE INDEX idx_audit_txn
    ON transaction_audit(transaction_id);


-- =========================================
-- TRANSACTION REQUEST INDEX
-- =========================================

CREATE INDEX idx_request_problem
    ON transaction_request(request_id DESC)
    WHERE outcome <> 'SUCCESS';


-- =========================================
-- UPDATE STATISTICS
-- =========================================

ANALYZE;