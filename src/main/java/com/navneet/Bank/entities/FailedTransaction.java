package com.navneet.Bank.entities;
import jakarta.persistence.*;

@Entity
@Table(name = "failed_transaction")
public class FailedTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long failedId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id", referencedColumnName = "transaction_id",nullable = false, unique = true)
    private BankTransaction transaction;

    @Enumerated(EnumType.STRING)
    @Column(name = "error_category", nullable = false, length = 50)
    private ErrorCategory errorCategory;

    @Column(name = "reason", nullable = false, length = 255)
    private String reason;
    protected FailedTransaction() {}

    public FailedTransaction(BankTransaction transaction, ErrorCategory errorCategory, String reason) {
        this.transaction = transaction;
        this.errorCategory = errorCategory;
        this.reason = reason;
    }
    public BankTransaction getTransaction() {
        return transaction;
    }

    public void setTransaction(BankTransaction transaction) {
        this.transaction = transaction;
    }

    public ErrorCategory getErrorCategory() {
        return errorCategory;
    }

    public void setErrorCategory(ErrorCategory errorCategory) {
        this.errorCategory = errorCategory;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

}
