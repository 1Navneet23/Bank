package com.navneet.Bank.repositories;

import com.navneet.Bank.entities.TransactionRequest;
import com.navneet.Bank.entities.TransactionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface TransactionRequestRepository extends JpaRepository<TransactionRequest,Long> {
    long countByTransactionId(String transactionId);
    long countByOutcome(TransactionStatus outcome);
    List<TransactionRequest> findTop50ByOutcomeNotOrderByRequestIdDesc(TransactionStatus outcome);

    @Query("select r.errorCategory, count(r) from TransactionRequest r "
            + "where r.errorCategory is not null group by r.errorCategory")
    List<Object[]> countByCategory();
}
