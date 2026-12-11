package com.navneet.Bank.integration;

import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.TransactionType;
import com.navneet.Bank.services.TransactionProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
public abstract class IntegrationTestBase {
    private static final AtomicLong SEQ = new AtomicLong();
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected TransactionProcessor processor;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("TRUNCATE TABLE failed_transaction, transaction_audit, bank_transaction, "
                + "transaction_request, account, customer RESTART IDENTITY CASCADE");
    }

    protected String newId() { return "TX" + SEQ.incrementAndGet(); }

    protected UUID createAccount(String balance, String status) {
        long n = SEQ.incrementAndGet();
        Long customerId = jdbc.queryForObject(
                "insert into customer(name, contact) values (?, ?) returning customer_id",
                Long.class, "Test " + n, "9" + String.format("%09d", n));
        return jdbc.queryForObject(
                "insert into account(cust_id, balance, status) values (?, ?, ?) returning id",
                UUID.class, customerId, new BigDecimal(balance), status);
    }

    protected BigDecimal balanceOf(UUID id) {
        return jdbc.queryForObject("select balance from account where id = ?", BigDecimal.class, id);
    }

    protected int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }

    protected TxnRequest deposit(String id, UUID account, String amount) {
        return new TxnRequest(id, TransactionType.DEPOSIT, null, account, new BigDecimal(amount));
    }
    protected TxnRequest withdraw(String id, UUID account, String amount) {
        return new TxnRequest(id, TransactionType.WITHDRAWAL, account, null, new BigDecimal(amount));
    }
    protected TxnRequest transfer(String id, UUID from, UUID to, String amount) {
        return new TxnRequest(id, TransactionType.TRANSFER, from, to, new BigDecimal(amount));
    }

    protected <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        try {
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> { ready.countDown(); go.await(); return task.call(); }));
            }
            assertTrue(ready.await(30, TimeUnit.SECONDS), "threads did not start");
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) results.add(f.get(60, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}