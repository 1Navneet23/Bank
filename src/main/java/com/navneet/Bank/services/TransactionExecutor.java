package com.navneet.Bank.services;


import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.TransactionStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class TransactionExecutor {
    private static final int QUEUE_CAPACITY = 1000;
    private final TransactionProcessor processor;

    public TransactionExecutor(TransactionProcessor processor) {
        this.processor = processor;
    }

    public RunResult run(List<TxnRequest> requests, int threads) throws InterruptedException {
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        ThreadPoolExecutor executor = new ThreadPoolExecutor(threads, threads, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(QUEUE_CAPACITY),
                (task, pool) -> {                       // queue full: wait for room instead of throwing
                    try {
                        pool.getQueue().put(task);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });

        long start = System.nanoTime();
        for (TxnRequest n : requests) {
            executor.execute(() -> {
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
        executor.awaitTermination(1, TimeUnit.HOURS);
        long millis = (System.nanoTime() - start) / 1_000_000;

        return new RunResult(threads, requests.size(), success.get(), rejected.get(), failed.get(), millis);
    }
}
