package com.navneet.Bank.dto;



import com.navneet.Bank.entities.ErrorCategory;
import com.navneet.Bank.entities.TransactionStatus;


public record TxnResult(String transactionId, TransactionStatus status,
                        ErrorCategory category, String reason) {}