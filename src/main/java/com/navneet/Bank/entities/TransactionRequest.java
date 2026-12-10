package com.navneet.Bank.entities;


import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
@Entity
@Table(name="transaction_request")
public class TransactionRequest {
    @Id
    @GeneratedValue(strategy= GenerationType.IDENTITY)
    @Column(name="request_id")
    private Long requestId;
    @Column(name="transaction_id",length=50)
    private String transactionId;
    @Column(name="transaction_type",length=30)
    private String transactionType;
    @Column(name="source_account",length=50)
    private String sourceAccount;
    @Column(name="destination_account",length=50)
    private String destinationAccount;
    @Column(name="amount",precision = 15,scale = 2)
    private BigDecimal amount;
    @Enumerated(EnumType.STRING)
    @Column(name="outcome",nullable = false,length = 10)
    private TransactionStatus outcome;
    @Enumerated(EnumType.STRING)
    @Column(name="error_category",length=50)
    private ErrorCategory errorCategory;
    @Column(name="reason",length=255)
    private String reasons;
    protected TransactionRequest() {}
    public TransactionRequest(String transactionId, String transactionType, String sourceAccount,
                              String destinationAccount, BigDecimal amount, TransactionStatus outcome,
                              ErrorCategory errorCategory, String reason) {
        this.transactionId = transactionId;
        this.transactionType = transactionType;
        this.sourceAccount = sourceAccount;
        this.destinationAccount = destinationAccount;
        this.amount = amount;
        this.outcome = outcome;
        this.errorCategory = errorCategory;
        this.reasons = reason;
    }
    @CreationTimestamp

    @Column(name = "received_at",nullable = false,updatable = false)
    private OffsetDateTime receivedAt;
    public Long getRequestId(){
        return requestId;
    }
    public void setRequestId(Long request_id){
        this.requestId=request_id;
    }
    public String getTransactionId(){
        return transactionId;
    }
    public void setTransactionId(String transaction_id){
        this.transactionId=transaction_id;
    }
    public String getTransactionType() { return transactionType; }
    public void setTransactionType(String transactionType) { this.transactionType = transactionType; }
    public String getSourceAccount() { return sourceAccount; }
    public void setSourceAccount(String sourceAccount) { this.sourceAccount = sourceAccount; }
    public String getDestinationAccount() { return destinationAccount; }
    public void setDestinationAccount(String destinationAccount) { this.destinationAccount = destinationAccount; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public TransactionStatus getOutcome() { return outcome; }
    public void setOutcome(TransactionStatus outcome) { this.outcome = outcome; }
    public ErrorCategory getErrorCategory() { return errorCategory; }
    public void setErrorCategory(ErrorCategory errorCategory) { this.errorCategory = errorCategory; }
    public String getReason() { return reasons; }
    public void setReason(String reason) { this.reasons = reason; }
    public OffsetDateTime getReceivedAt() { return receivedAt; }


}
