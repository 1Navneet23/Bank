package com.navneet.Bank.repositories;

import com.navneet.Bank.entities.BankTransaction;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BankTransactionRepository extends JpaRepository<BankTransaction,Long>{
    Optional<BankTransaction> findByTransactionId(String transactionId);
    boolean existsByTransactionId(String transactionId);
    @Query("select t from BankTransaction t where t.sourceAccount.accId = :id "
            + "or (t.destinationAccount.accId = :id and (t.sourceAccount is null "
            + "or t.status = com.navneet.Bank.entities.TransactionStatus.SUCCESS)) "
            + "order by t.id desc")

    List<BankTransaction> history(@Param("id") UUID id, Pageable pageable);

}
