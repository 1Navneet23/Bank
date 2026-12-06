package com.navneet.Bank.entities;
import jakarta.persistence.*;

@Entity
@Table(name="customer")
public class Customer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name="customer_id")
    private Long id;
    @Column(name="name",nullable = false, length = 100)
    private String name;
    @Column(name="contact",nullable = false,unique = true, length = 15)
    private String contact;
}
