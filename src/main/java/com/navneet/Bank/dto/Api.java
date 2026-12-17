
package com.navneet.Bank.dto;

import com.navneet.Bank.entities.AccountStatus;
import com.navneet.Bank.entities.ErrorCategory;
import com.navneet.Bank.entities.TransactionStatus;
import com.navneet.Bank.entities.TransactionType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;


public final class Api {
    private Api() {}

    public record CreateAccount(String name, String contact) {}
    public record Money(String transactionId, BigDecimal amount) {}
    public record Transfer(String transactionId, UUID toAccountId, BigDecimal amount) {}
    public record StatusChange(AccountStatus status) {}


    public record AccountView(UUID id, Long customerId, String customerName,
                              BigDecimal balance, AccountStatus status) {}
    public record TxnView(String transactionId, TransactionType type, BigDecimal amount,
                          TransactionStatus status, UUID source, UUID destination,
                          OffsetDateTime createdAt) {}
    public record ProblemView(String transactionId, String type, String source, String destination,
                              BigDecimal amount, TransactionStatus outcome, ErrorCategory category,
                              String reason, OffsetDateTime receivedAt) {}
    public record Summary(long accounts, BigDecimal totalBalance,
                          Map<String, Long> requestsByOutcome, Map<String, Long> problemsByCategory) {}
    public record ErrorBody(String error, String message) {}
    public record Register(String name, String contact, String username, String password) {}
    public record Login(String username, String password) {}
    public record Token(String token, String role) {}
}