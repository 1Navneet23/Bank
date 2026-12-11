package com.navneet.Bank.integration;

import com.navneet.Bank.entities.TransactionStatus;
import com.navneet.Bank.repositories.TransactionAuditRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

class RollbackTest extends IntegrationTestBase {


    @MockitoBean TransactionAuditRepository auditRepository;

    @Test
    void failureAfterTheDebitRollsEverythingBack() {
        UUID from = createAccount("1000.00", "ACTIVE");
        UUID to = createAccount("500.00", "ACTIVE");
        String id = newId();
        doThrow(new RuntimeException("simulated failure")).doReturn(null)
                .when(auditRepository).save(any());

        TransactionStatus status = processor.process(transfer(id, from, to, "300.00"));

        assertEquals(TransactionStatus.FAILED, status);
        assertEquals(0, new BigDecimal("1000.00").compareTo(balanceOf(from)));
        assertEquals(0, new BigDecimal("500.00").compareTo(balanceOf(to)));
        assertEquals(0, count("select count(*) from bank_transaction where status = 'SUCCESS'"));
        assertEquals("SYSTEM_FAILURE", jdbc.queryForObject(
                "select error_category from transaction_request where transaction_id = ?", String.class, id));
        assertEquals(1, count("select count(*) from failed_transaction where transaction_id = ?", id));
    }

    @Test
    void transferToFrozenAccountChangesNothing() {
        UUID from = createAccount("1000.00", "ACTIVE");
        UUID to = createAccount("500.00", "FROZEN");
        String id = newId();

        TransactionStatus status = processor.process(transfer(id, from, to, "300.00"));

        assertEquals(TransactionStatus.REJECTED, status);
        assertEquals(0, new BigDecimal("1000.00").compareTo(balanceOf(from)));
        assertEquals(0, new BigDecimal("500.00").compareTo(balanceOf(to)));
        assertEquals("ACCOUNT_INACTIVE", jdbc.queryForObject(
                "select error_category from failed_transaction where transaction_id = ?", String.class, id));
    }
}