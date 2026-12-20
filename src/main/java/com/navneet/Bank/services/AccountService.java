package com.navneet.Bank.services;


import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.*;
import com.navneet.Bank.exceptions.AccountNotFoundException;
import com.navneet.Bank.repositories.AccountRepository;
import com.navneet.Bank.repositories.CustomerRepository;
import com.navneet.Bank.util.LogMask;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.navneet.Bank.dto.TxnResult;
import java.math.BigDecimal;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.slf4j.Logger;

@Service
public class AccountService {

    private final CustomerRepository customers;
    private final AccountRepository accounts;
    private final TransactionProcessor processor;
    private static final Logger log=LoggerFactory.getLogger(AccountService.class);
    public AccountService(CustomerRepository customers, AccountRepository accounts,
                          TransactionProcessor processor) {
        this.customers = customers;
        this.accounts = accounts;
        this.processor = processor;
    }

    @Transactional
    public UUID openAccount(String name, String contact) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Name is required");
        if (name.length() > 100) throw new IllegalArgumentException("Name must be at most 100 characters");
        if (contact == null || !contact.matches("[6-9][0-9]{9}"))
            throw new IllegalArgumentException("Contact must be a 10-digit mobile number");
        Customer c = new Customer();
        c.setName(name);
        c.setContact(contact);
        customers.save(c);

        Account a = new Account();
        a.setCustomer(c);
        a.setBalance(BigDecimal.ZERO);
        a.setStatus(AccountStatus.ACTIVE);
        return accounts.save(a).getAccId();
    }

    @Transactional(readOnly = true)
    public BigDecimal balanceOf(UUID accountId) {
        return accounts.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Account not found"))
                .getBalance();
    }

    @Transactional
    public void changeStatus(UUID accountId, AccountStatus status) {
        Account a = accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Account not found"));
        a.setStatus(status);
    }
    @Transactional
    public void freezeOrActivate(UUID accountId, AccountStatus target) {
        Account a = accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Account not found"));
        AccountStatus old = a.getStatus();
        boolean switchable = (old == AccountStatus.ACTIVE || old == AccountStatus.FROZEN)
                && (target == AccountStatus.ACTIVE || target == AccountStatus.FROZEN);
        if (!switchable) {
            throw new IllegalArgumentException("Only ACTIVE and FROZEN accounts can be switched between those two");
        }
        if (old == target) {
            return;
        }
        a.setStatus(target);
        log.info("event=STATUS_CHANGE account={} from={} to={}", LogMask.account(accountId), old, target);
    }

    @Transactional
    public UUID openAdditionalAccount(Long customerId) {
        Customer c = customers.findById(customerId)
                .orElseThrow(() -> new AccountNotFoundException("Customer not found"));
        Account a = new Account();
        a.setCustomer(c);
        a.setBalance(BigDecimal.ZERO);
        a.setStatus(AccountStatus.ACTIVE);
        return accounts.save(a).getAccId();
    }
    public TxnResult deposit(String transactionId, UUID accountId, BigDecimal amount) {
        return processor.handle(new TxnRequest(transactionId, TransactionType.DEPOSIT,
                null, accountId, amount));
    }

    public TxnResult withdraw(String transactionId, UUID accountId, BigDecimal amount) {
        return processor.handle(new TxnRequest(transactionId, TransactionType.WITHDRAWAL,
                accountId, null, amount));
    }

    public TxnResult transfer(String transactionId, UUID fromAccountId, UUID toAccountId,
                              BigDecimal amount) {
        return processor.handle(new TxnRequest(transactionId, TransactionType.TRANSFER,
                fromAccountId, toAccountId, amount));
    }
}
