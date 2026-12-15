package com.navneet.Bank.repositories;

import com.navneet.Bank.entities.Account;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface AccountRepository extends JpaRepository<Account,UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name="jakarta.persistence.lock.timeout",value="5000"))
    @Query("select a from Account a where a.accId=:id")
    Optional<Account> findByIdForUpdate(@Param("id")UUID id);

    @Query("select coalesce(sum(a.balance),0)from Account a")
    BigDecimal sumAllBalances();
    List<Account> findByCustomerId(Long customerId);
}
