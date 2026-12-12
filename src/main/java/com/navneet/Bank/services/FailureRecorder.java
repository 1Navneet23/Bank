package com.navneet.Bank.services;

import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.*;
import com.navneet.Bank.repositories.AccountRepository;
import com.navneet.Bank.repositories.BankTransactionRepository;
import com.navneet.Bank.repositories.FailedTransactionRepository;
import com.navneet.Bank.repositories.TransactionAuditRepository;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
@Service
public class FailureRecorder {
    private final AccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final TransactionAuditRepository audits;
    private final FailedTransactionRepository failures;
    private final static Logger log=LoggerFactory.getLogger(FailureRecorder.class);
    public FailureRecorder(AccountRepository accounts, BankTransactionRepository transactions,
                           TransactionAuditRepository audits, FailedTransactionRepository failures) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.audits = audits;
        this.failures = failures;
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(TxnRequest r, TransactionStatus status, ErrorCategory category,String reason,long duration){
        boolean storable =switch(category){
            case INSUFFICIENT_BALANCE ,ACCOUNT_INACTIVE,SYSTEM_FAILURE->true;
            default->false;
        };
        if(!storable || transactions.existsByTransactionId(r.transactionId()))return;
        Account source = find(r.sourceId());
        Account destination = find(r.destinationId());
        if ((r.sourceId() != null && source == null) || (r.destinationId() != null && destination == null)) return;

        BankTransaction txn = transactions.saveAndFlush(new BankTransaction(r.transactionId(), r.type(), r.amount(), status, source, destination));
        failures.save(new FailedTransaction(txn, category, reason));
        audits.save(new TransactionAudit(txn, Thread.currentThread().getName(), duration));
        log.debug("event=FAILURE_STORED category={} status={}",category,status);
    }
    private Account find(UUID id) {
        return id == null ? null : accounts.findById(id).orElse(null);
    }


}
