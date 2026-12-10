package com.navneet.Bank.executions;



import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.TransactionStatus;
import com.navneet.Bank.services.TransactionProcessor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;


@Component
public class TransactionExecutor {
    private static final int QUEUE_CAPACITY = 1000;
    private final TransactionProcessor processor;
    public TransactionExecutor(TransactionProcessor processor){
        this.processor=processor;
    }
    public RunList run(List<TxnRequest> r,int thread) throws InterruptedException{
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        long start=System.nanoTime();
        AtomicInteger threadNumber = new AtomicInteger(1);
        ThreadPoolExecutor executor=new ThreadPoolExecutor(thread,thread,0L, TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(QUEUE_CAPACITY),
                task -> new Thread(task, "txn-worker-" + threadNumber.getAndIncrement()),
                new WaitWhenFull());
        try{
            for(TxnRequest n:r){
                executor.execute(()-> {
                    TransactionStatus status;
                    try {
                        status = processor.process(n);
                    } catch (RuntimeException e) {
                        status = TransactionStatus.FAILED;
                    }
                    switch (status) {
                        case SUCCESS -> success.incrementAndGet();
                        case REJECTED -> rejected.incrementAndGet();
                        case FAILED -> failed.incrementAndGet();
                    }

                });
            }
            executor.shutdown();
            if (!executor.awaitTermination(2, TimeUnit.HOURS)) {
                throw new IllegalStateException("Run did not finish in time");
            }
        } finally {
            executor.shutdownNow();
        }

        long millis=(System.nanoTime()-start)/1_000_000;
        return new RunList(thread,r.size(),success.get(),rejected.get(),failed.get(),millis);
    }
    private static class WaitWhenFull implements RejectedExecutionHandler {
        @Override
        public void rejectedExecution(Runnable task,ThreadPoolExecutor executor){
            try{
                executor.getQueue().put(task);
            }catch (InterruptedException e){
                Thread.currentThread().interrupt();
                throw new RejectedExecutionException("Interrupted while waiting for queue space", e);
            }
        }

    }
}
