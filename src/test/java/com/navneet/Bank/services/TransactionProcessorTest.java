package com.navneet.Bank.services;

import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.ErrorCategory;
import com.navneet.Bank.entities.TransactionRequest;
import com.navneet.Bank.entities.TransactionStatus;
import com.navneet.Bank.entities.TransactionType;
import com.navneet.Bank.exceptions.AccountInactiveException;
import com.navneet.Bank.exceptions.AccountNotFoundException;
import com.navneet.Bank.exceptions.DuplicateTransactionException;
import com.navneet.Bank.exceptions.InsufficientBalanceException;
import com.navneet.Bank.exceptions.InvalidTransactionException;
import com.navneet.Bank.repositories.BankTransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionProcessorTest {

    static final TxnRequest R = new TxnRequest("T1", TransactionType.DEPOSIT,
            null, new UUID(0, 1), new BigDecimal("10.00"));

    @Mock TransactionService service;
    @Mock FailureRecorder recorder;
    @Mock RequestLogService requestLog;
    @Mock BankTransactionRepository transactions;
    @InjectMocks TransactionProcessor processor;

    private void check(RuntimeException thrown, TransactionStatus status, ErrorCategory category) {
        doThrow(thrown).when(service).execute(R);

        assertEquals(status, processor.process(R));

        ArgumentCaptor<TransactionRequest> row = ArgumentCaptor.forClass(TransactionRequest.class);
        verify(requestLog).record(row.capture());
        assertEquals(status, row.getValue().getOutcome());
        assertEquals(category, row.getValue().getErrorCategory());
        verify(recorder).record(eq(R), eq(status), eq(category), anyString(), anyLong());
    }

    @Test
    void successWritesNoFailureRecords() {
        assertEquals(TransactionStatus.SUCCESS, processor.process(R));
        verifyNoInteractions(requestLog, recorder);
    }

    @Test
    void insufficientBalanceIsRejected() {
        check(new InsufficientBalanceException("x"), TransactionStatus.REJECTED, ErrorCategory.INSUFFICIENT_BALANCE);
    }

    @Test
    void inactiveAccountIsRejected() {
        check(new AccountInactiveException("x"), TransactionStatus.REJECTED, ErrorCategory.ACCOUNT_INACTIVE);
    }

    @Test
    void missingAccountIsRejected() {
        check(new AccountNotFoundException("x"), TransactionStatus.REJECTED, ErrorCategory.ACCOUNT_NOT_FOUND);
    }

    @Test
    void invalidRequestIsRejected() {
        check(new InvalidTransactionException("x"), TransactionStatus.REJECTED, ErrorCategory.INVALID_TRANSACTION);
    }

    @Test
    void duplicateIsRejected() {
        check(new DuplicateTransactionException("x"), TransactionStatus.REJECTED, ErrorCategory.DUPLICATE_TRANSACTION);
    }

    @Test
    void unexpectedErrorIsFailedWithSystemFailure() {
        check(new RuntimeException("boom"), TransactionStatus.FAILED, ErrorCategory.SYSTEM_FAILURE);   // <- enum name
    }

    @Test
    void integrityErrorForExistingIdIsADuplicate() {
        when(transactions.existsByTransactionId("T1")).thenReturn(true);
        check(new DataIntegrityViolationException("dup"), TransactionStatus.REJECTED, ErrorCategory.DUPLICATE_TRANSACTION);
    }

    @Test
    void integrityErrorForUnknownIdIsASystemFailure() {
        check(new DataIntegrityViolationException("other"), TransactionStatus.FAILED, ErrorCategory.SYSTEM_FAILURE);   // <- enum name
    }

    @Test
    void processNeverThrowsWhenRecordingFails() {
        doThrow(new InvalidTransactionException("bad")).when(service).execute(R);
        doThrow(new RuntimeException("db down")).when(requestLog).record(any());
        doThrow(new RuntimeException("db down")).when(recorder).record(any(), any(), any(), any(), anyLong());

        assertEquals(TransactionStatus.REJECTED, processor.process(R));
    }
}