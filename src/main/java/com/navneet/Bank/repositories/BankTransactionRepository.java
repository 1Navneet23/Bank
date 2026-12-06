package com.navneet.Bank.repositories;

import com.navneet.Bank.entities.BankTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BankTransactionRepository extends JpaRepository<BankTransaction,Long>{
    Optional<BankTransaction> findByTransactionId(String transactionId);
    boolean existsByTransactionId(String transactionId);
}
