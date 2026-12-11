package com.navneet.Bank.services;
import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.Account;
import com.navneet.Bank.entities.AccountStatus;
import com.navneet.Bank.entities.BankTransaction;
import com.navneet.Bank.entities.TransactionAudit;
import com.navneet.Bank.entities.TransactionRequest;
import com.navneet.Bank.entities.TransactionType;
import com.navneet.Bank.exceptions.AccountInactiveException;
import com.navneet.Bank.exceptions.AccountNotFoundException;
import com.navneet.Bank.exceptions.DuplicateTransactionException;
import com.navneet.Bank.exceptions.InsufficientBalanceException;
import com.navneet.Bank.exceptions.InvalidTransactionException;
import com.navneet.Bank.repositories.AccountRepository;
import com.navneet.Bank.repositories.BankTransactionRepository;
import com.navneet.Bank.repositories.TransactionAuditRepository;
import com.navneet.Bank.repositories.TransactionRequestRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import static com.navneet.Bank.entities.TransactionType.DEPOSIT;
import static com.navneet.Bank.entities.TransactionType.TRANSFER;
import static com.navneet.Bank.entities.TransactionType.WITHDRAWAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    static final UUID A = new UUID(0, 1);   // smaller id
    static final UUID B = new UUID(0, 2);   // larger id

    @Mock AccountRepository accounts;
    @Mock BankTransactionRepository transactions;
    @Mock TransactionAuditRepository audits;
    @Mock TransactionRequestRepository requests;
    @InjectMocks TransactionService service;

    static TxnRequest req(String id, TransactionType type, UUID src, UUID dst, String amount) {
        return new TxnRequest(id, type, src, dst, amount == null ? null : new BigDecimal(amount));
    }

    static Account account(String balance, AccountStatus status) {
        Account a = new Account();
        a.setBalance(new BigDecimal(balance));
        a.setStatus(status);
        return a;
    }
    static Stream<TxnRequest> invalidRequests() {
        return Stream.of(
                req("T1", DEPOSIT, null, A, null),
                req("T1", DEPOSIT, null, A, "0"),
                req("T1", DEPOSIT, null, A, "-5.00"),
                req("T1", DEPOSIT, null, A, "10.123"),
                req("T1", DEPOSIT, null, A, "10000000000000.00"),
                req(null, DEPOSIT, null, A, "10"),
                req("  ", DEPOSIT, null, A, "10"),
                req("T".repeat(21), DEPOSIT, null, A, "10"),
                req("T1", null, null, A, "10"),
                req("T1", DEPOSIT, A, A, "10"),
                req("T1", DEPOSIT, null, null, "10"),
                req("T1", WITHDRAWAL, null, null, "10"),
                req("T1", WITHDRAWAL, A, B, "10"),
                req("T1", TRANSFER, A, null, "10"),
                req("T1", TRANSFER, null, B, "10"),
                req("T1", TRANSFER, A, A, "10"));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void invalidRequestIsRejectedBeforeAnyLock(TxnRequest r) {
        assertThrows(InvalidTransactionException.class, () -> service.execute(r));
        verifyNoInteractions(accounts, transactions);
    }



    @Test
    void successfulWithdrawalReducesBalanceAndSavesRecords() {
        Account acc = account("100.00", AccountStatus.ACTIVE);
        when(accounts.findByIdForUpdate(A)).thenReturn(Optional.of(acc));

        service.execute(req("T1", WITHDRAWAL, A, null, "40.00"));

        assertEquals(0, new BigDecimal("60.00").compareTo(acc.getBalance()));
        verify(transactions).saveAndFlush(any(BankTransaction.class));
        verify(audits).save(any(TransactionAudit.class));
        verify(requests).save(any(TransactionRequest.class));
    }

    @Test
    void insufficientBalanceThrowsAndChangesNothing() {
        Account acc = account("100.00", AccountStatus.ACTIVE);
        when(accounts.findByIdForUpdate(A)).thenReturn(Optional.of(acc));

        assertThrows(InsufficientBalanceException.class,
                () -> service.execute(req("T1", WITHDRAWAL, A, null, "500.00")));

        assertEquals(0, new BigDecimal("100.00").compareTo(acc.getBalance()));
        verify(transactions, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = AccountStatus.class, names = {"FROZEN", "INACTIVE", "KYC_INCOMPLETE"})
    void inactiveAccountIsRejected(AccountStatus status) {
        when(accounts.findByIdForUpdate(A)).thenReturn(Optional.of(account("100.00", status)));

        assertThrows(AccountInactiveException.class,
                () -> service.execute(req("T1", DEPOSIT, null, A, "10.00")));
        verify(transactions, never()).saveAndFlush(any());
    }

    @Test
    void missingAccountIsRejected() {
        when(accounts.findByIdForUpdate(A)).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class,
                () -> service.execute(req("T1", DEPOSIT, null, A, "10.00")));
    }

    @Test
    void alreadyUsedTransactionIdIsRejected() {
        when(accounts.findByIdForUpdate(A)).thenReturn(Optional.of(account("100.00", AccountStatus.ACTIVE)));
        when(transactions.existsByTransactionId("T1")).thenReturn(true);

        assertThrows(DuplicateTransactionException.class,
                () -> service.execute(req("T1", DEPOSIT, null, A, "10.00")));
        verify(transactions, never()).saveAndFlush(any());
    }



    @Test
    void transferFromSmallerToLargerIdLocksSmallerFirst() {
        checkLockOrder(A, B);
    }

    @Test
    void transferFromLargerToSmallerIdAlsoLocksSmallerFirst() {
        checkLockOrder(B, A);
    }

    private void checkLockOrder(UUID from, UUID to) {
        when(accounts.findByIdForUpdate(A)).thenReturn(Optional.of(account("500.00", AccountStatus.ACTIVE)));
        when(accounts.findByIdForUpdate(B)).thenReturn(Optional.of(account("500.00", AccountStatus.ACTIVE)));

        service.execute(req("T1", TRANSFER, from, to, "100.00"));

        InOrder order = inOrder(accounts);
        order.verify(accounts).findByIdForUpdate(A);
        order.verify(accounts).findByIdForUpdate(B);
    }
}

