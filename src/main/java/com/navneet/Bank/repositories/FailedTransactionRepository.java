package com.navneet.Bank.repositories;

import com.navneet.Bank.entities.FailedTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FailedTransactionRepository extends JpaRepository<FailedTransaction,Long> {
    Optional<FailedTransaction> findByTransaction_TransactionId(String transactionId);
}
