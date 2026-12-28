package com.flm.dao;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.flm.model.Customer;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
    Optional<Customer> findByEmailIgnoreCase(String email);
}
