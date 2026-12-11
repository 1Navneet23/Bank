package com.navneet.Bank.integration;

import com.navneet.Bank.entities.TransactionStatus;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AuditTrailTest extends IntegrationTestBase {

    @Test
    void successHasAnAuditRowWithThreadAndDuration() {
        UUID acc = createAccount("1000.00", "ACTIVE");
        String id = newId();

        assertEquals(TransactionStatus.SUCCESS, processor.process(deposit(id, acc, "50.00")));

        Map<String, Object> audit = jdbc.queryForMap(
                "select thread_name, duration from transaction_audit where transaction_id = ?", id);
        assertFalse(((String) audit.get("thread_name")).isBlank());
        assertTrue(((Number) audit.get("duration")).longValue() >= 0);
    }

    @Test
    void insufficientBalanceIsStoredWithItsReason() {
        UUID acc = createAccount("100.00", "ACTIVE");
        String id = newId();

        assertEquals(TransactionStatus.REJECTED, processor.process(withdraw(id, acc, "500.00")));

        assertEquals("REJECTED", jdbc.queryForObject(
                "select status from bank_transaction where transaction_id = ?", String.class, id));
        assertEquals("INSUFFICIENT_BALANCE", jdbc.queryForObject(
                "select error_category from failed_transaction where transaction_id = ?", String.class, id));
        assertEquals("REJECTED", jdbc.queryForObject(
                "select outcome from transaction_request where transaction_id = ?", String.class, id));
    }

    @Test
    void invalidAmountIsOnlyInTheRequestLog() {
        UUID acc = createAccount("100.00", "ACTIVE");
        String id = newId();

        assertEquals(TransactionStatus.REJECTED, processor.process(deposit(id, acc, "-5.00")));

        assertEquals(0, count("select count(*) from bank_transaction where transaction_id = ?", id));
        assertEquals(0, count("select count(*) from failed_transaction where transaction_id = ?", id));
        assertEquals("INVALID_TRANSACTION", jdbc.queryForObject(
                "select error_category from transaction_request where transaction_id = ?", String.class, id));
        assertNotNull(jdbc.queryForObject(
                "select reason from transaction_request where transaction_id = ?", String.class, id));
    }

    @Test
    void unknownAccountIsOnlyInTheRequestLog() {
        String id = newId();

        assertEquals(TransactionStatus.REJECTED,
                processor.process(withdraw(id, UUID.randomUUID(), "10.00")));

        assertEquals(0, count("select count(*) from bank_transaction where transaction_id = ?", id));
        assertEquals("ACCOUNT_NOT_FOUND", jdbc.queryForObject(
                "select error_category from transaction_request where transaction_id = ?", String.class, id));
    }
}

