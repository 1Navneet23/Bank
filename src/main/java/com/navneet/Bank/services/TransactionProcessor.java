package com.navneet.Bank.services;

import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.dto.TxnResult;
import com.navneet.Bank.entities.ErrorCategory;
import com.navneet.Bank.entities.TransactionRequest;
import com.navneet.Bank.entities.TransactionStatus;
import com.navneet.Bank.exceptions.BankException;
import com.navneet.Bank.exceptions.SystemFailureException;
import com.navneet.Bank.util.LogMask;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

@Service
public class TransactionProcessor {
    private static final BigDecimal MAX = new BigDecimal("9999999999999.99");
    private static final String SYSTEM_MESSAGE = "Unexpected system error";

    private final TransactionService service;
    private final FailureRecorder recorder;
    private final RequestLogService requestLog;
    private final static Logger log = LoggerFactory.getLogger(TransactionProcessor.class);

    public TransactionProcessor(TransactionService service, FailureRecorder recorder,
                                RequestLogService requestLog) {
        this.service = service;
        this.recorder = recorder;
        this.requestLog = requestLog;
    }

     public TransactionStatus process(TxnRequest r) {
        return handle(r).status();
    }

    public TxnResult handle(TxnRequest r) {
        long start = System.nanoTime();
        MDC.put("txnId", String.valueOf(r.transactionId()));
        try {
            log.debug("event=START op={} source={} destination={}", r.type(),
                    LogMask.account(r.sourceId()), LogMask.account(r.destinationId()));
            service.execute(r);
            log.info("event=RESULT status=SUCCESS op={} source={} destination={} amount={} durationMs={}",
                    r.type(), LogMask.account(r.sourceId()), LogMask.account(r.destinationId()),
                    r.amount(), (System.nanoTime() - start) / 1_000_000);
            return new TxnResult(r.transactionId(), TransactionStatus.SUCCESS, null, null);
        } catch (SystemFailureException e) {
            fail(r, TransactionStatus.FAILED, e.getErrorCategory(), e.getMessage(), start, e);
            return new TxnResult(r.transactionId(), TransactionStatus.FAILED,
                    e.getErrorCategory(), SYSTEM_MESSAGE);
        } catch (BankException e) {
            fail(r, TransactionStatus.REJECTED, e.getErrorCategory(), e.getMessage(), start, null);
            return new TxnResult(r.transactionId(), TransactionStatus.REJECTED,
                    e.getErrorCategory(), e.getMessage());
        } catch (RuntimeException e) {
            fail(r, TransactionStatus.FAILED, ErrorCategory.SYSTEM_FAILURE, SYSTEM_MESSAGE, start, e);
            return new TxnResult(r.transactionId(), TransactionStatus.FAILED,
                    ErrorCategory.SYSTEM_FAILURE, SYSTEM_MESSAGE);
        } finally {
            MDC.clear();
        }
    }

    private void fail(TxnRequest r, TransactionStatus status, ErrorCategory category,
                      String reason, long start, Throwable cause) {
        long duration = (System.nanoTime() - start) / 1_000_000;
        if (reason != null && reason.length() > 255) {
            reason = reason.substring(0, 255);
        }
        if (status == TransactionStatus.FAILED) {
            log.error("event=RESULT status={} category={} op={} source={} destination={} reason=\"{}\" durationMs={}",
                    status, category, r.type(), LogMask.account(r.sourceId()),
                    LogMask.account(r.destinationId()), reason, duration, cause);
        } else {
            log.warn("event=RESULT status={} category={} op={} source={} destination={} reason=\"{}\" durationMs={}",
                    status, category, r.type(), LogMask.account(r.sourceId()),
                    LogMask.account(r.destinationId()), reason, duration);
        }
        try {
            requestLog.record(row(r, status, category, reason));   // own transaction
        } catch (RuntimeException e) {
            log.error("event=BOOKKEEPING_FAILED target=transaction_request", e);
        }
        try {
            recorder.record(r, status, category, reason, duration);
        } catch (RuntimeException e) {
            log.warn("event=BOOKKEEPING_SKIPPED target=failed_transaction reason={}",
                    e.getClass().getSimpleName());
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