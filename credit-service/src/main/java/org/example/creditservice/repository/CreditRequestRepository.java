package org.example.creditservice.repository;

import org.example.creditservice.entities.CreditRequest;
import org.example.creditservice.entities.CreditStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CreditRequestRepository extends JpaRepository<CreditRequest, Long> {
    Optional<CreditRequest> findByReference(String reference);

    Optional<CreditRequest> findByReferenceAndCustomerId(String reference, Long customerId);

    List<CreditRequest> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    List<CreditRequest> findByStatusOrderByCreatedAtDesc(CreditStatus status);

    List<CreditRequest> findAllByOrderByCreatedAtDesc();
}
