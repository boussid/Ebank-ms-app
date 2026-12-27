package org.example.statementservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;
import java.time.Instant;

@Embeddable
public record StatementLine(
        @Column(name = "operation_date") Instant date,
        @Column(name = "operation_type", length = 6) String type,
        @Column(precision = 15, scale = 2) BigDecimal amount,
        @Column(precision = 15, scale = 2) BigDecimal balanceAfter,
        @Column(length = 140) String description) {
}
