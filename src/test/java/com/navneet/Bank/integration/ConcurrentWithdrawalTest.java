package com.navneet.Bank.integration;

import com.navneet.Bank.entities.TransactionStatus;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcurrentWithdrawalTest extends IntegrationTestBase {


    @RepeatedTest(50)
    void twoCompetingWithdrawalsOnlyOneSucceeds() throws Exception {
        UUID acc = createAccount("10000.00", "ACTIVE");
        String idA = newId();
        String idB = newId();
        List<Callable<TransactionStatus>> tasks = List.of(
                () -> processor.process(withdraw(idA, acc, "7000.00")),
                () -> processor.process(withdraw(idB, acc, "5000.00")));

        List<TransactionStatus> results = runTogether(tasks);

        assertEquals(1, results.stream().filter(s -> s == TransactionStatus.SUCCESS).count());
        assertEquals(1, results.stream().filter(s -> s == TransactionStatus.REJECTED).count());
        BigDecimal balance = balanceOf(acc);
        assertTrue(balance.compareTo(new BigDecimal("3000.00")) == 0
                || balance.compareTo(new BigDecimal("5000.00")) == 0, "balance was " + balance);
        assertEquals(1, count("select count(*) from failed_transaction "
                + "where error_category = 'INSUFFICIENT_BALANCE'"));
    }

    @Test
    void fiftyWithdrawalsNeverOverdrawTheAccount() throws Exception {
        UUID acc = createAccount("10000.00", "ACTIVE");
        List<Callable<TransactionStatus>> tasks = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            String id = newId();
            tasks.add(() -> processor.process(withdraw(id, acc, "300.00")));
        }

        List<TransactionStatus> results = runTogether(tasks);

        assertEquals(33, results.stream().filter(s -> s == TransactionStatus.SUCCESS).count());
        assertEquals(17, results.stream().filter(s -> s == TransactionStatus.REJECTED).count());
        assertEquals(0, new BigDecimal("100.00").compareTo(balanceOf(acc)));
    }
}