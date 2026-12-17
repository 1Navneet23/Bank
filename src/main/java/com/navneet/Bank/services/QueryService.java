
package com.navneet.Bank.services;

import com.navneet.Bank.dto.Api.*;
import com.navneet.Bank.entities.*;
import com.navneet.Bank.exceptions.AccountNotFoundException;
import com.navneet.Bank.repositories.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class QueryService {

    private final AccountRepository accounts;
    private final CustomerRepository customers;
    private final BankTransactionRepository transactions;
    private final TransactionRequestRepository requests;

    public QueryService(AccountRepository accounts, CustomerRepository customers,
                        BankTransactionRepository transactions, TransactionRequestRepository requests) {
        this.accounts = accounts;
        this.customers = customers;
        this.transactions = transactions;
        this.requests = requests;
    }

    public AccountView account(UUID id) {
        return view(accounts.findById(id)
                .orElseThrow(() -> new AccountNotFoundException("Account not found")));
    }

    public List<AccountView> accountsByContact(String contact) {
        Customer c = customers.findByContact(contact)
                .orElseThrow(() -> new AccountNotFoundException("No customer with this contact number"));
        return accounts.findByCustomerId(c.getId()).stream().map(this::view).toList();
    }

    public List<AccountView> allAccounts(int page) {
        return accounts.findAll(PageRequest.of(Math.max(page, 0), 50, Sort.by("accId")))
                .map(this::view).getContent();
    }

    public List<TxnView> history(UUID accountId) {
        if (!accounts.existsById(accountId)) {
            throw new AccountNotFoundException("Account not found");
        }
        return transactions.history(accountId, PageRequest.of(0, 50)).stream().map(this::view).toList();
    }

    public List<ProblemView> recentProblems() {
        return requests.findTop50ByOutcomeNotOrderByRequestIdDesc(TransactionStatus.SUCCESS).stream()
                .map(r -> new ProblemView(r.getTransactionId(), r.getTransactionType(),
                        r.getSourceAccount(), r.getDestinationAccount(), r.getAmount(),
                        r.getOutcome(), r.getErrorCategory(), r.getReason(), r.getReceivedAt()))
                .toList();
    }

    public Summary summary() {
        Map<String, Long> byOutcome = new LinkedHashMap<>();
        for (TransactionStatus s : TransactionStatus.values()) {
            byOutcome.put(s.name(), (long) requests.countByOutcome(s));
        }
        Map<String, Long> byCategory = new LinkedHashMap<>();
        for (Object[] row : requests.countByCategory()) {
            byCategory.put(String.valueOf(row[0]), ((Number) row[1]).longValue());
        }
        BigDecimal total = accounts.sumAllBalances();
        return new Summary(accounts.count(), total == null ? BigDecimal.ZERO : total,
                byOutcome, byCategory);
    }

    private AccountView view(Account a) {
        return new AccountView(a.getAccId(), a.getCustomer().getId(), a.getCustomer().getName(),
                a.getBalance(), a.getStatus());
    }

    private TxnView view(BankTransaction t) {
        return new TxnView(t.getTransactionId(), t.getTransactionType(), t.getAmount(), t.getStatus(),
                t.getSourceAccount() == null ? null : t.getSourceAccount().getAccId(),
                t.getDestinationAccount() == null ? null : t.getDestinationAccount().getAccId(),
                t.getCreatedAt());
    }
    public List<AccountView> accountsOfCustomer(Long customerId) {
        return accounts.findByCustomerId(customerId).stream().map(this::view).toList();
    }
}