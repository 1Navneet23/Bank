package com.navneet.Bank.repositories;

import com.navneet.Bank.entities.TransactionRequest;
import com.navneet.Bank.entities.TransactionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRequestRepository extends JpaRepository<TransactionRequest,Long> {
    long countByTransactionId(String transactionId);
    long countByOutcome(TransactionStatus outcome);
}
