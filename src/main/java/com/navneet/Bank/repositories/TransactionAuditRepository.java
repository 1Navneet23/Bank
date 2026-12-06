package com.navneet.Bank.repositories;

import com.navneet.Bank.entities.TransactionAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransactionAuditRepository extends JpaRepository<TransactionAudit,Long> {
    List<TransactionAudit>findByTransaction_TransactionId(String transactionId);
}
