package com.navneet.Bank.entities;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name="Account")
public class Account {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column
    private UUID accId;
    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name = "cust_id", nullable = false)//@JoinColumn: Specifies which database column stores the foreign key.
    private Customer customer;
    @Column(name="Balance",nullable = false, precision = 15, scale = 2)
    private BigDecimal balance;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private AccountStatus status;

}
