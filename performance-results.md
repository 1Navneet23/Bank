Workload: 50000 requests, 1000 accounts, seed 42

| Workers | Time (ms) | Successful | Rejected | Failed | TPS | Max waiting for connection | Active-session waits | Deadlocks | Checks |
|---|---|---|---|---|---|---|---|---|---|
| 1 | 164616 | 47559 | 2441 | 0 | 303.7 | 0 | CPU 74%, IO 19%, Client 7% | 0 | OK |
| 5 | 36023 | 47559 | 2441 | 0 | 1388.0 | 0 | CPU 60%, Client 20%, IO 15%, Lock 4%, LWLock 2% | 0 | OK |
| 10 | 38382 | 47559 | 2441 | 0 | 1302.7 | 0 | CPU 41%, Client 20%, LWLock 14%, Lock 13%, IO 13% | 0 | OK |
| 20 | 37570 | 47559 | 2441 | 0 | 1330.8 | 0 | Lock 33%, LWLock 27%, CPU 20%, Client 13%, IO 7%, IPC 0% | 0 | OK |
