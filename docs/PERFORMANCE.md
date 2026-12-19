# Performance results and analysis

## 1. What was measured

| Setting | Value |
|---|---|
| Workload | 50,000 requests (deposits, withdrawals, transfers) on 1,000 accounts, random seed 42 |
| Worker threads | 1, 5, 10, 20 |
| Same input every time | Before each run the data is reset to the identical starting state, and the same 50,000 requests are replayed in the same order. A warm-up pass runs first. |
| Connection pool | HikariCP, maximum 25 connections |
| Logging | Application log level `ERROR` during the runs (so log writing does not distort the timings) |
| Database | PostgreSQL 18 on the same machine as the application |
| Hardware | CPU: ____ cores / ____ threads, RAM: ____ GB, storage: SSD / HDD (fill in) |
| Measured per run | total time, successful / rejected / failed counts, TPS (requests per second), the most threads that had to wait for a free database connection, what the active database sessions were waiting for (sampled from `pg_stat_activity`), deadlocks (database counter before and after), and a money-conservation check |

Run it with: `.\mvnw spring-boot:run "-Dspring-boot.run.profiles=simulate"`. The raw table is written to `performance-results.md`.

## 2. Results

| Workers | Time (ms) | Successful | Rejected | Failed | TPS | Speed-up vs 1 worker | Efficiency | Max waiting for connection | Deadlocks | Money check |
|---|---|---|---|---|---|---|---|---|---|---|
| 1  | 164,616 | 47,559 | 2,441 | 0 |   303.7 | 1.00x | 100% | 0 | 0 | OK |
| 5  |  36,023 | 47,559 | 2,441 | 0 | 1,388.0 | 4.57x |  91% | 0 | 0 | OK |
| 10 |  38,382 | 47,559 | 2,441 | 0 | 1,302.7 | 4.29x |  43% | 0 | 0 | OK |
| 20 |  37,570 | 47,559 | 2,441 | 0 | 1,330.8 | 4.38x |  22% | 0 | 0 | OK |

Speed-up = time with 1 worker divided by time with N workers. Efficiency = speed-up divided by N (100% would mean every extra thread adds a full thread's worth of work).

What the active database sessions were waiting for (share of samples):

| Workers | CPU | Client | IO | Lock | LWLock | Other |
|---|---|---|---|---|---|---|
| 1  | 74% | 7%  | 19% | 0%  | 0%  | |
| 5  | 60% | 20% | 15% | 4%  | 2%  | |
| 10 | 41% | 20% | 13% | 13% | 14% | |
| 20 | 20% | 13% | 7%  | 33% | 27% | |

How to read the wait types:
- **CPU:** the session is running, not waiting.
- **Client:** the database is waiting for the application to send the next statement (network and Java time between statements).
- **IO:** waiting for the disk, mostly writing the transaction log at commit.
- **Lock:** waiting for a **row lock** held by another transaction, here the account rows.
- **LWLock:** waiting for a short internal lock on a shared structure inside PostgreSQL (for example the transaction-log buffers).

## 3. Correctness did not change with concurrency

Every row has the same 47,559 successful, 2,441 rejected and 0 failed requests, so the outcome of the workload does not depend on how many threads ran it.
There were **no deadlocks** in any run, and after every run the **total of all balances equalled the starting total** (money check OK).
This is the evidence that the locking design in [DESIGN.md](DESIGN.md) holds under load, not only in the unit tests.

## 4. Why more threads stop helping (diminishing returns)

**Going from 1 to 5 workers is close to ideal** (4.57x, 91% efficiency): with one worker the database sits idle between
requests, waiting for Java, so more workers fill the gaps.

**From 5 to 20 workers the throughput does not rise at all.** TPS goes 1,388, 1,303, 1,331. The differences between these three are within normal
run-to-run variation on a laptop, so the honest reading is "flat", not "slightly worse". Efficiency falls from 91% to 22%. The wait table shows why:

1. **Row-lock waiting takes over.** A transaction keeps the locks on its accounts until its commit finishes, and two requests that touch the same account must run
   one after the other however many threads exist. The share of samples spent waiting for row locks grows from 4% (5 workers) to 13% (10) to 33% (20).
   More threads just means a longer queue at the same accounts.
   The workload makes this worse: report 1 (top accounts by volume) shows that the busiest 10 accounts each have about 1,300 stored transactions,
   about 13,000 in total, while an even spread of the roughly 48,600 stored rows would give each account only about 50 to 100. A few "hot" accounts
   receive a large part of all requests, so many threads queue on the same rows.
2. **Shared structures inside PostgreSQL become busy.** Internal-lock waiting rises from 2% to 14% to 27%. Every commit writes to the same
   transaction log, so that part of the work is shared by all sessions and cannot be spread over more threads.
3. **The CPU is no longer the limit.** Active CPU time falls from 60% to 20% of samples. The sessions are not computing, they are queuing.
4. **The application and the database share one machine.** More runnable threads than the machine has cores also adds switching overhead on top.
5. **The connection pool is not the cause.** "Max waiting for connection" is 0 in every run; with a pool of 25 no thread ever waited for a connection.

This is the usual shape described by Amdahl's law: the part of the work that has to happen one at a time (lock hand-over and log writes) sets a ceiling,
and adding workers only increases the waiting on that part.

## 5. Conclusion

- On this machine the best operating point is about **5 worker threads**, around **1,400 TPS**. More threads give no extra throughput and add contention.
- The bottleneck is **the database, not the application or the connection pool**: waiting for row locks and for internal locks.
- Correctness holds at every concurrency level.

**What could raise the ceiling (not implemented):** hold locks for less time (fewer statements per transaction, for example writing the audit row and the request row
in one statement); batch the log writes; run the database on a separate machine or faster storage; and, for very hot accounts, an architecture that splits the
balance across several rows. Relaxing `synchronous_commit` would also be faster but is not appropriate for a bank, because a crash could lose a confirmed transaction.

## 6. Possible follow-up (not run)

If the limit is contention inside the database, then limiting how many sessions can be active at once should not make an overloaded run slower, and might help.
An earlier run with a pool of 10 and INFO logging reached about 2,060 to 2,100 TPS at 10 and 20 workers, but it also changed the logging level, so it proves
nothing about the pool. A clean test would repeat the 20-worker run with only `--spring.datasource.hikari.maximum-pool-size=10` changed. This was not done for the submission.
