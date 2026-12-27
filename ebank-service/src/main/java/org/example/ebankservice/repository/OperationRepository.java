package org.example.ebankservice.repository;

import org.example.ebankservice.entities.Operation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface OperationRepository extends JpaRepository<Operation, Long> {
    List<Operation> findByAccountIdOrderByDateDescIdDesc(String accountId);

    List<Operation> findByDateGreaterThanEqualAndDateLessThanOrderByAccountIdAscDateAscIdAsc(Instant from, Instant to);
}
