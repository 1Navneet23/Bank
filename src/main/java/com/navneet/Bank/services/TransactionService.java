package com.navneet.Bank.services;



import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.*;
import com.navneet.Bank.exceptions.*;
import com.navneet.Bank.repositories.AccountRepository;
import com.navneet.Bank.repositories.BankTransactionRepository;
import com.navneet.Bank.repositories.TransactionAuditRepository;
import com.navneet.Bank.repositories.TransactionRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

@Service
public class TransactionService {

    static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999.99");

    private final AccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final TransactionAuditRepository audits;
    private final TransactionRequestRepository requests;

    public TransactionService(AccountRepository accounts, BankTransactionRepository transactions,
                              TransactionAuditRepository audits, TransactionRequestRepository requests) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.audits = audits;
        this.requests = requests;
    }

    /** One database transaction per request. Any exception rolls back everything done here. */
    @Transactional
    public void execute(TxnRequest r) {
        long start = System.nanoTime();
        validate(r);

        Map<UUID, Account> locked = lockAccounts(r);

        if (transactions.existsByTransactionId(r.transactionId())) {
            throw new DuplicateTransactionException("Transaction id already used: " + r.transactionId());
        }

        Account source = r.sourceId() == null ? null : locked.get(r.sourceId());
        Account destination = r.destinationId() == null ? null : locked.get(r.destinationId());

        if (source != null) requireActive(source);
        if (destination != null) requireActive(destination);
        if (source != null && source.getBalance().compareTo(r.amount()) < 0) {
            throw new InsufficientBalanceException("Insufficient balance");
        }

        BankTransaction txn = transactions.saveAndFlush(new BankTransaction(
                r.transactionId(), r.type(), r.amount(), TransactionStatus.SUCCESS, source, destination));

        if (source != null) source.setBalance(source.getBalance().subtract(r.amount()));
        if (destination != null) destination.setBalance(destination.getBalance().add(r.amount()));

        long millis = (System.nanoTime() - start) / 1_000_000;
        audits.save(new TransactionAudit(txn, Thread.currentThread().getName(), millis));

        TransactionRequest row = new TransactionRequest();
        row.setTransactionId(r.transactionId());
        row.setTransactionType(r.type().name());
        row.setSourceAccount(r.sourceId() == null ? null : r.sourceId().toString());
        row.setDestinationAccount(r.destinationId() == null ? null : r.destinationId().toString());
        row.setAmount(r.amount());
        row.setOutcome(TransactionStatus.SUCCESS);
        requests.save(row);
    }

    private void validate(TxnRequest r) {
        if (r.transactionId() == null || r.transactionId().isBlank() || r.transactionId().length() > 20)
            throw new InvalidTransactionException("Transaction id must be 1-20 characters");
        if (r.type() == null)
            throw new InvalidTransactionException("Transaction type is required");
        BigDecimal a = r.amount();
        if (a == null || a.signum() <= 0)
            throw new InvalidTransactionException("Amount must be greater than zero");
        if (a.stripTrailingZeros().scale() > 2)
            throw new InvalidTransactionException("Amount cannot have more than 2 decimal places");
        if (a.compareTo(MAX_AMOUNT) > 0)
            throw new InvalidTransactionException("Amount is too large");

        UUID s = r.sourceId();
        UUID d = r.destinationId();
        switch (r.type()) {
            case DEPOSIT -> {
                if (s != null || d == null)
                    throw new InvalidTransactionException("Deposit needs a destination account only");
            }
            case WITHDRAWAL -> {
                if (s == null || d != null)
                    throw new InvalidTransactionException("Withdrawal needs a source account only");
            }
            case TRANSFER -> {
                if (s == null || d == null)
                    throw new InvalidTransactionException("Transfer needs source and destination");
                if (s.equals(d))
                    throw new InvalidTransactionException("Source and destination must differ");
            }
        }
    }

    /** Locks in ascending UUID order, so two opposite transfers can never deadlock. */
    private Map<UUID, Account> lockAccounts(TxnRequest r) {
        TreeSet<UUID> ids = new TreeSet<>();
        if (r.sourceId() != null) ids.add(r.sourceId());
        if (r.destinationId() != null) ids.add(r.destinationId());

        Map<UUID, Account> locked = new HashMap<>();
        for (UUID id : ids) {
            Account acc = accounts.findByIdForUpdate(id)
                    .orElseThrow(() -> new AccountNotFoundException("Account not found: " + id));
            locked.put(id, acc);
        }
        return locked;
    }

    private void requireActive(Account a) {
        if (a.getStatus() != AccountStatus.ACTIVE) {
            throw new AccountInactiveException("Account is not active: " + a.getStatus());
        }
    }
}