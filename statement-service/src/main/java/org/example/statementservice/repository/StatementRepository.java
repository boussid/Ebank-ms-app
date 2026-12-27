package org.example.statementservice.repository;

import org.example.statementservice.entities.Statement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StatementRepository extends JpaRepository<Statement, Long> {
    Optional<Statement> findByAccountIdAndMonth(String accountId, String month);

    List<Statement> findByCustomerIdOrderByMonthDescAccountIdAsc(Long customerId);

    List<Statement> findByMonthOrderByCustomerIdAscAccountIdAsc(String month);

    long countByMonth(String month);
}
