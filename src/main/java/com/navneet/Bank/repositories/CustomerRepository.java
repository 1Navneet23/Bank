package com.navneet.Bank.repositories;

import com.navneet.Bank.entities.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer,Long> {
    Optional<Customer> findByContact(String contact);
}
