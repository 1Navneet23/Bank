package com.navneet.Bank.integration;

import com.navneet.Bank.entities.TransactionStatus;
import org.junit.jupiter.api.RepeatedTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeadLockTest extends IntegrationTestBase {

    @RepeatedTest(5)
    void oppositeTransfersAllFinishWithoutDeadlock() throws Exception {
        UUID a = createAccount("100000.00", "ACTIVE");
        UUID b = createAccount("100000.00", "ACTIVE");
        List<Callable<TransactionStatus>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String id1 = newId();
            String id2 = newId();
            tasks.add(() -> processor.process(transfer(id1, a, b, "10.00")));
            tasks.add(() -> processor.process(transfer(id2, b, a, "10.00")));
        }

        List<TransactionStatus> results = runTogether(tasks);   // a deadlock would time out here

        assertTrue(results.stream().allMatch(s -> s == TransactionStatus.SUCCESS));
        assertEquals(0, new BigDecimal("200000.00").compareTo(balanceOf(a).add(balanceOf(b))));
    }
}
