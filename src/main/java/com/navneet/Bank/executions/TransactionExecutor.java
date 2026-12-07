package com.navneet.Bank.executions;
import com.navneet.Bank.services.TransactionProcessor;
import org.springframework.stereotype.Component;

@Component
public class TransactionExecutor {
    private static final int QUEUE_CAPACITY=1000;
    private final TransactionProcessor processor;
}
