package com.navneet.Bank.integration;

import com.navneet.Bank.entities.TransactionStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IdempotencyTest extends IntegrationTestBase {

    @Test
    void repeatedIdChangesTheBalanceOnlyOnce() {
        UUID acc = createAccount("1000.00", "ACTIVE");
        String id = newId();

        assertEquals(TransactionStatus.SUCCESS, processor.process(deposit(id, acc, "100.00")));
        assertEquals(TransactionStatus.REJECTED, processor.process(deposit(id, acc, "100.00")));

        assertEquals(0, new BigDecimal("1100.00").compareTo(balanceOf(acc)));
        assertEquals(1, count("select count(*) from bank_transaction where transaction_id = ?", id));
        assertEquals(2, count("select count(*) from transaction_request where transaction_id = ?", id));
        assertEquals(1, count("select count(*) from transaction_request "
                + "where transaction_id = ? and error_category = 'DUPLICATE_TRANSACTION'", id));
    }

    @Test
    void sameIdSentByTenThreadsAtOnceSucceedsOnce() throws Exception {
        UUID acc = createAccount("1000.00", "ACTIVE");
        String id = newId();
        List<Callable<TransactionStatus>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> processor.process(deposit(id, acc, "100.00")));
        }

        List<TransactionStatus> results = runTogether(tasks);

        assertEquals(1, results.stream().filter(s -> s == TransactionStatus.SUCCESS).count());
        assertEquals(9, results.stream().filter(s -> s == TransactionStatus.REJECTED).count());
        assertEquals(0, new BigDecimal("1100.00").compareTo(balanceOf(acc)));
        assertEquals(1, count("select count(*) from bank_transaction where transaction_id = ?", id));
    }

    @Test
    void sameIdOnDifferentAccountsStillSucceedsOnce() throws Exception {
        UUID a1 = createAccount("1000.00", "ACTIVE");
        UUID a2 = createAccount("1000.00", "ACTIVE");
        String id = newId();
        List<Callable<TransactionStatus>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            UUID target = i % 2 == 0 ? a1 : a2;
            tasks.add(() -> processor.process(deposit(id, target, "100.00")));
        }

        List<TransactionStatus> results = runTogether(tasks);

        assertEquals(1, results.stream().filter(s -> s == TransactionStatus.SUCCESS).count());
        assertEquals(0, new BigDecimal("2100.00").compareTo(balanceOf(a1).add(balanceOf(a2))));
        assertEquals(1, count("select count(*) from bank_transaction where transaction_id = ?", id));
    }
}