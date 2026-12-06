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

}
