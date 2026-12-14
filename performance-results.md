Workload: 50000 requests, 1000 accounts, seed 42

| Workers | Time (ms) | Successful | Rejected | Failed | TPS | Max waiting for connection | Active-session waits | Deadlocks | Checks |
|---|---|---|---|---|---|---|---|---|---|
| 1 | 219360 | 47559 | 2441 | 0 | 227.9 | 0 | CPU 63%, Client 22%, IO 15% | 0 | OK |
| 5 | 38144 | 47559 | 2441 | 0 | 1310.8 | 0 | CPU 58%, Client 19%, IO 12%, LWLock 8%, Lock 3%, Timeout 0% | 0 | OK |
| 10 | 24244 | 47559 | 2441 | 0 | 2062.4 | 1 | CPU 43%, Client 33%, Lock 9%, IO 8%, LWLock 7% | 0 | OK |
| 20 | 23755 | 47559 | 2441 | 0 | 2104.8 | 11 | CPU 42%, Client 30%, IO 11%, Lock 10%, LWLock 6%, Timeout 0% | 0 | OK |
