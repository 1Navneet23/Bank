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
| Hardware | 12th Gen Intel Core i5-12450H, 8 cores / 12 threads; RAM 16 GB; 512 GB SSD |
| Measured per run | total time, successful / rejected / failed counts, TPS (requests per second), the most threads that had to wait for a free database connection, what the active database sessions were waiting for (sampled from `pg_stat_activity`), deadlocks (database counter before and after), and a money-conservation check |

Run it with: `.\mvnw spring-boot:run "-Dspring-boot.run.profiles=simulate"`. The raw table is written to `performance-results.md`.

## 2. Results

| Workers | Time (ms) | Successful | Rejected | Failed | TPS | Speed-up vs 1 worker | Efficiency | Max waiting for connection | Deadlocks | Money check |
|---|---|---|---|---|---|---|---|---|---|---|
| 1  | 100,214 | 47,559 | 2,441 | 0 |   498.9 | 1.00x | 100% | 0 | 0 | OK |
| 5  |  27,667 | 47,559 | 2,441 | 0 | 1,807.2 | 3.62x |  72% | 0 | 0 | OK |
| 10 |  16,461 | 47,559 | 2,441 | 0 | 3,037.5 | 6.09x |  61% | 0 | 0 | OK |
| 20 |  14,406 | 47,559 | 2,441 | 0 | 3,470.8 | 6.96x |  35% | 0 | 0 | OK |

Each row is **a single run**, with the application and the database on one machine, so the figures vary from run to run. An earlier run of the same workload on the same machine
gave lower throughput (about 304 to 1,388 TPS) before the final settings were in place (log level, pool size, indexes); which of these mattered most was not isolated.
Read the shape of the curve, not the exact values.

Speed-up = time with 1 worker divided by time with N workers. Efficiency = speed-up divided by N (100% would mean every extra thread adds a full thread's worth of work).

What the active database sessions were waiting for (share of samples):

| Workers | CPU | Client | IO | Lock | LWLock | Other |
|---|---|---|---|---|---|---|
| 1  | 61% | 21% | 18% | 0%  | 0%  | |
| 5  | 59% | 21% | 10% | 4%  | 6%  | |
| 10 | 50% | 20% | 8%  | 11% | 11% | |
| 20 | 23% | 12% | 6%  | 25% | 35% | Timeout 1% |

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

**Going from 1 to 10 workers pays off well.** Speed-up is 3.62x at 5 workers (72% efficiency) and 6.09x at 10 (61%): with one worker the database sits idle
between requests, waiting for Java ("Client" is 21% of the samples), so more workers fill the gaps.

**From 10 to 20 workers the gain almost disappears.** Doubling the threads raises TPS only from 3,038 to 3,471 (+14%), and efficiency falls from 61% to 35%.
The wait table shows why:

1. **Row-lock waiting takes over.** A transaction keeps the locks on its accounts until its commit finishes, and two requests that touch the same account must run
   one after the other however many threads exist. The share of samples spent waiting for row locks grows from 4% (5 workers) to 11% (10) to 25% (20).
   More threads just means a longer queue at the same accounts.
   The workload makes this worse: report 1 (top accounts by volume) shows that the busiest 10 accounts each have about 1,300 stored transactions,
   about 13,000 in total, while an even spread of the roughly 48,600 stored rows would give each account only about 50 to 100. A few "hot" accounts
   receive a large part of all requests, so many threads queue on the same rows.
2. **Shared structures inside PostgreSQL become busy.** Internal-lock waiting rises from 6% to 11% to 35%. Every commit writes to the same
   transaction log, so that part of the work is shared by all sessions and cannot be spread over more threads.
3. **The CPU is no longer the limit.** Active CPU time falls from 59% (5 workers) to 50% (10) to 23% (20) of samples. The sessions are not computing, they are queuing.
4. **The application and the database share one machine.** More runnable threads than the machine has cores also adds switching overhead on top.
5. **The connection pool is not the cause.** "Max waiting for connection" is 0 in every run; with a pool of 25 no thread ever waited for a connection.

This is the usual shape described by Amdahl's law: the part of the work that has to happen one at a time (lock hand-over and log writes) sets a ceiling,
and adding workers only increases the waiting on that part.

## 5. Conclusion

- Throughput rises with every step (499, 1,807, 3,038, 3,471 TPS), but the gain per added thread shrinks. **About 10 workers is the knee of the curve**:
  it reaches 88% of the 20-worker throughput with half the threads. 20 workers is still the fastest tested, at 35% efficiency. More than 20 workers was not tested.
- The bottleneck is **the database, not the application or the connection pool**: waiting for row locks and for internal locks.
- Correctness holds at every concurrency level.

**What could raise the ceiling (not implemented):** hold locks for less time (fewer statements per transaction, for example writing the audit row and the request row
in one statement); batch the log writes; run the database on a separate machine or faster storage; and, for very hot accounts, an architecture that splits the
balance across several rows. Relaxing `synchronous_commit` would also be faster but is not appropriate for a bank, because a crash could lose a confirmed transaction.

## 6. Possible follow-up (not run)

If the limit is contention inside the database, then limiting how many sessions can be active at once might help the 20-worker case.
A clean test would repeat the 20-worker run with only `--spring.datasource.hikari.maximum-pool-size=10` changed. This was not done for the submission.
 