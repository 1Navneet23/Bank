package com.navneet.Bank.services;


import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.TransactionStatus;
import com.navneet.Bank.entities.TransactionType;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;


@Service
public class AccountService {

    private final TransactionProcessor processor;

    public AccountService(TransactionProcessor processor) {
        this.processor = processor;
    }

    public TransactionStatus deposit(String transactionId, UUID accountId, BigDecimal amount) {
        return processor.process(new TxnRequest(transactionId, TransactionType.DEPOSIT,
                null, accountId, amount));
    }

    public TransactionStatus withdraw(String transactionId, UUID accountId, BigDecimal amount) {
        return processor.process(new TxnRequest(transactionId, TransactionType.WITHDRAWAL,
                accountId, null, amount));
    }

    public TransactionStatus transfer(String transactionId, UUID fromAccountId, UUID toAccountId,
                                      BigDecimal amount) {
        return processor.process(new TxnRequest(transactionId, TransactionType.TRANSFER,
                fromAccountId, toAccountId, amount));
    }
}
