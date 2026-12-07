package com.navneet.Bank.dto;
import com.navneet.Bank.entities.TransactionType;

import java.math.BigDecimal;
import java.util.UUID;
public record TxnRequest(String transactionId, TransactionType type, UUID sourceId, UUID destinationId, BigDecimal amount) {
}
