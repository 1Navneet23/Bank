package com.navneet.Bank.repositories;

import com.navneet.Bank.entities.Account;
import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface AccountRepository extends JpaRepository<Account,UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "customer")
    Page<Account> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "customer")

    @Query("select a from Account a where a.accId=:id")
    Optional<Account> findByIdForUpdate(@Param("id")UUID id);

    @Query("select coalesce(sum(a.balance),0)from Account a")
    BigDecimal sumAllBalances();
    List<Account> findByCustomerId(Long customerId);
}
