# Sample structured logs

These lines are real output from `logs/bank.log`, captured with `logging.level.com.navneet.Bank=DEBUG` while one request of each kind was sent.
(The default level is `INFO`, which leaves out the `DEBUG` lines.) Account ids are masked to their last 8 characters. Passwords and tokens are never logged.

## How to read a line

```
2026-12-19T22:39:35.821 level=WARN  thread=http-nio-8081-exec-4 txnId=LOG-INS-1 logger=c.n.B.s.TransactionProcessor event=RESULT status=REJECTED category=INSUFFICIENT_BALANCE op=WITHDRAWAL source=****1216fe42 destination=- reason="Insufficient balance" durationMs=4
```

| Field | Meaning |
|---|---|
| timestamp (first column) | when the line was written |
| `level` | `DEBUG` internal steps, `INFO` success and status changes, `WARN` a request that was refused, `ERROR` an unexpected system failure |
| `thread` | the thread that handled the request, to separate concurrent requests |
| `txnId` | the transaction id given by the caller. Every line of one transaction carries it, so `grep txnId=LOG-INS-1` shows the whole story. `-` means no transaction |
| `event` | `START`, `LOCKED`, `RESULT`, `FAILURE_STORED`, `STATUS_CHANGE` |
| `status` | `SUCCESS`, `REJECTED` (the rules refused it) or `FAILED` (a system error) |
| `category` | the error category: `INVALID_TRANSACTION`, `INSUFFICIENT_BALANCE`, `ACCOUNT_INACTIVE`, `DUPLICATE_TRANSACTION`, `SYSTEM_FAILURE` |
| `op` | `DEPOSIT`, `WITHDRAWAL` or `TRANSFER` |
| `source`, `destination` | the masked account ids (`-` when not used) |
| `durationMs` | time to process the request, in milliseconds |

## 1. Successful deposit

```
2026-12-19T22:38:09.765 level=DEBUG thread=http-nio-8081-exec-1 txnId=LOG-DEP-1 logger=c.n.B.s.TransactionProcessor event=START op=DEPOSIT source=- destination=****1216fe42
2026-12-19T22:38:09.780 level=DEBUG thread=http-nio-8081-exec-1 txnId=LOG-DEP-1 logger=c.n.B.s.TransactionService event=LOCKED account=****1216fe42
2026-12-19T22:38:09.924 level=INFO  thread=http-nio-8081-exec-1 txnId=LOG-DEP-1 logger=c.n.B.s.TransactionProcessor event=RESULT status=SUCCESS op=DEPOSIT source=- destination=****1216fe42 amount=500 durationMs=159
```

`LOCKED` is the row lock taken before the balance is read. `SUCCESS` is logged only after the commit. The first request after startup is slower (159 ms) than the later ones (about 10 ms).

## 2. Invalid amount (-5)

```
2026-12-19T22:38:19.206 level=DEBUG thread=http-nio-8081-exec-2 txnId=LOG-NEG-1 logger=c.n.B.s.TransactionProcessor event=START op=DEPOSIT source=- destination=****1216fe42
2026-12-19T22:38:19.211 level=WARN  thread=http-nio-8081-exec-2 txnId=LOG-NEG-1 logger=c.n.B.s.TransactionProcessor event=RESULT status=REJECTED category=INVALID_TRANSACTION op=DEPOSIT source=- destination=****1216fe42 reason="Amount must be greater than zero" durationMs=5
```

Refused before any account is locked, so there is no `LOCKED` line.

## 3. Withdrawal above the balance

```
2026-12-19T22:39:35.817 level=DEBUG thread=http-nio-8081-exec-4 txnId=LOG-INS-1 logger=c.n.B.s.TransactionProcessor event=START op=WITHDRAWAL source=****1216fe42 destination=-
2026-12-19T22:39:35.819 level=DEBUG thread=http-nio-8081-exec-4 txnId=LOG-INS-1 logger=c.n.B.s.TransactionService event=LOCKED account=****1216fe42
2026-12-19T22:39:35.821 level=WARN  thread=http-nio-8081-exec-4 txnId=LOG-INS-1 logger=c.n.B.s.TransactionProcessor event=RESULT status=REJECTED category=INSUFFICIENT_BALANCE op=WITHDRAWAL source=****1216fe42 destination=- reason="Insufficient balance" durationMs=4
2026-12-19T22:39:35.852 level=DEBUG thread=http-nio-8081-exec-4 txnId=LOG-INS-1 logger=c.n.B.s.FailureRecorder event=FAILURE_STORED category=INSUFFICIENT_BALANCE status=REJECTED
```

The balance is untouched. `FAILURE_STORED` means the failure was saved in `failed_transaction` in its own transaction, so the record survives the rollback.

## 4. Freeze, withdrawal from the frozen account, unfreeze

```
2026-12-19T22:39:41.469 level=INFO  thread=http-nio-8081-exec-1 txnId=- logger=c.n.B.s.AccountService event=STATUS_CHANGE account=****1216fe42 from=ACTIVE to=FROZEN
2026-12-19T22:39:56.555 level=DEBUG thread=http-nio-8081-exec-7 txnId=LOG-FRZ-1 logger=c.n.B.s.TransactionProcessor event=START op=WITHDRAWAL source=****1216fe42 destination=-
2026-12-19T22:39:56.557 level=DEBUG thread=http-nio-8081-exec-7 txnId=LOG-FRZ-1 logger=c.n.B.s.TransactionService event=LOCKED account=****1216fe42
2026-12-19T22:39:56.559 level=WARN  thread=http-nio-8081-exec-7 txnId=LOG-FRZ-1 logger=c.n.B.s.TransactionProcessor event=RESULT status=REJECTED category=ACCOUNT_INACTIVE op=WITHDRAWAL source=****1216fe42 destination=- reason="Account is not active: FROZEN" durationMs=4
2026-12-19T22:39:56.574 level=DEBUG thread=http-nio-8081-exec-7 txnId=LOG-FRZ-1 logger=c.n.B.s.FailureRecorder event=FAILURE_STORED category=ACCOUNT_INACTIVE status=REJECTED
2026-12-19T22:40:02.639 level=INFO  thread=http-nio-8081-exec-5 txnId=- logger=c.n.B.s.AccountService event=STATUS_CHANGE account=****1216fe42 from=FROZEN to=ACTIVE
```

## 5. Duplicate transaction id

```
2026-12-19T22:40:48.216 level=DEBUG thread=http-nio-8081-exec-8 txnId=LOG-FRZ-1 logger=c.n.B.s.TransactionProcessor event=START op=WITHDRAWAL source=****1216fe42 destination=-
2026-12-19T22:40:48.218 level=DEBUG thread=http-nio-8081-exec-8 txnId=LOG-FRZ-1 logger=c.n.B.s.TransactionService event=LOCKED account=****1216fe42
2026-12-19T22:40:48.221 level=WARN  thread=http-nio-8081-exec-8 txnId=LOG-FRZ-1 logger=c.n.B.s.TransactionProcessor event=RESULT status=REJECTED category=DUPLICATE_TRANSACTION op=WITHDRAWAL source=****1216fe42 destination=- reason="Transaction id already used: LOG-FRZ-1" durationMs=4
```

`LOG-FRZ-1` was already stored by the refused withdrawal in section 4 (a stored failure uses up its id), so sending it again is recognised and does nothing to the balance.

## 6. Transfer to an account that does not exist

```
2026-12-20T19:44:51.487 level=DEBUG thread=http-nio-8081-exec-4 txnId=LOG-NF-1 logger=c.n.B.s.TransactionProcessor event=START op=TRANSFER source=****2bff549e destination=****00000000
2026-12-20T19:44:51.496 level=DEBUG thread=http-nio-8081-exec-4 txnId=LOG-NF-1 logger=c.n.B.s.TransactionService event=LOCKED account=****2bff549e
2026-12-20T19:44:51.508 level=WARN  thread=http-nio-8081-exec-4 txnId=LOG-NF-1 logger=c.n.B.s.TransactionProcessor event=RESULT status=REJECTED category=ACCOUNT_NOT_FOUND op=TRANSFER source=****2bff549e destination=****00000000 reason="Account not found" durationMs=21
```

Only the existing account is locked. The request is refused, no balance changes, and the HTTP answer is `404`. (A customer who names an unknown account in the URL gets `403` instead, from the access check, so this category appears in practice for the destination of a transfer.)

## 7. Unexpected system failure (ERROR)

This line is hard to trigger by hand, so it comes from the console output of `RollbackTest`, which forces a failure in the middle of a transfer:

```
2026-12-19T22:42:15.393 level=ERROR thread=main txnId=TX3 logger=c.n.B.s.TransactionProcessor event=RESULT status=FAILED category=SYSTEM_FAILURE op=TRANSFER source=****16d88a3b destination=****5257ac5c reason="Unexpected system error" durationMs=234
2026-12-19T22:42:15.426 level=DEBUG thread=main txnId=TX3 logger=c.n.B.s.FailureRecorder event=FAILURE_STORED category=SYSTEM_FAILURE status=FAILED
```

The whole transfer is rolled back (neither balance changes), and the failure is recorded with category `SYSTEM_FAILURE`. The reason text is generic on purpose: internal error messages are not exposed to the caller.