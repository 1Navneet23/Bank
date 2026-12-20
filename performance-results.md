Workload: 50000 requests, 1000 accounts, seed 42

| Workers | Time (ms) | Successful | Rejected | Failed | TPS | Max waiting for connection | Active-session waits | Deadlocks | Checks |
|---|---|---|---|---|---|---|---|---|---|
| 1 | 100214 | 47559 | 2441 | 0 | 498.9 | 0 | CPU 61%, Client 21%, IO 18% | 0 | OK |
| 5 | 27667 | 47559 | 2441 | 0 | 1807.2 | 0 | CPU 59%, Client 21%, IO 10%, LWLock 6%, Lock 4% | 0 | OK |
| 10 | 16461 | 47559 | 2441 | 0 | 3037.5 | 0 | CPU 50%, Client 20%, Lock 11%, LWLock 11%, IO 8% | 0 | OK |
| 20 | 14406 | 47559 | 2441 | 0 | 3470.8 | 0 | LWLock 35%, Lock 25%, CPU 23%, Client 12%, IO 6%, Timeout 1% | 0 | OK |
