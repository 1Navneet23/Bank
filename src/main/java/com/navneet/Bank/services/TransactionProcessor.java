package com.navneet.Bank.services;

import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.ErrorCategory;
import com.navneet.Bank.entities.TransactionRequest;
import com.navneet.Bank.entities.TransactionStatus;
import com.navneet.Bank.exceptions.BankException;
import com.navneet.Bank.exceptions.SystemFailureException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Objects;

@Service
public class TransactionProcessor {
    private static final BigDecimal MAX = new BigDecimal("9999999999999.99");

    private final TransactionService service;
    private final FailureRecorder recorder;
    private final RequestLogService requestLog;

    public TransactionProcessor(TransactionService service, FailureRecorder recorder,
                                RequestLogService requestLog) {
        this.service = service;
        this.recorder = recorder;
        this.requestLog = requestLog;
    }

    public TransactionStatus process(TxnRequest r) {
        long start = System.nanoTime();
        try {
            service.execute(r);
            return TransactionStatus.SUCCESS;
        } catch (SystemFailureException e) {
            fail(r, TransactionStatus.FAILED, e.getErrorCategory(), e.getMessage(), start);
            return TransactionStatus.FAILED;
        } catch (BankException e) {
            fail(r, TransactionStatus.REJECTED, e.getErrorCategory(), e.getMessage(), start);
            return TransactionStatus.REJECTED;
        } catch (RuntimeException e) {
            fail(r, TransactionStatus.FAILED, ErrorCategory.SYSTEM_FAILURE,
                    "Unexpected system error", start);
            return TransactionStatus.FAILED;
        }
    }

    private void fail(TxnRequest r, TransactionStatus status, ErrorCategory category,
                      String reason, long start) {
        long duration = (System.nanoTime() - start) / 1_000_000;
        if (reason != null && reason.length() > 255) {
            reason = reason.substring(0, 255);
        }
        try {
            requestLog.record(row(r, status, category, reason));   // own transaction
        } catch (RuntimeException e) {
            // logging will be added here in the next step
        }
        try {
            recorder.record(r, status, category, reason, duration);
        } catch (RuntimeException e) {
            // another thread already stored this id; the request row is enough
        }
    }

    private TransactionRequest row(TxnRequest r, TransactionStatus status,
                                   ErrorCategory category, String reason) {
        String id = r.transactionId();
        if (id != null && id.length() > 50) id = id.substring(0, 50);
        BigDecimal amount = r.amount();
        if (amount != null && amount.abs().compareTo(MAX) > 0) amount = null;   // would overflow NUMERIC(15,2)
        return new TransactionRequest(id, r.type() == null ? null : r.type().name(),
                Objects.toString(r.sourceId(), null), Objects.toString(r.destinationId(), null),
                amount, status, category, reason);
    }
}