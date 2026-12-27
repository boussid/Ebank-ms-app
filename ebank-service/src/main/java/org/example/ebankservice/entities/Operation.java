package org.example.ebankservice.entities;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

/** Mouvement sur un compte. Le solde après l'opération sert aux relevés (soldes d'ouverture et de clôture). */
@Entity
@Table(name = "bank_operation", indexes = @Index(columnList = "accountId, date"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Operation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, updatable = false)
    private String accountId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private OperationType type;
    @Column(nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal balanceAfter;
    @Column(nullable = false, updatable = false)
    private Instant date;
    @Column(length = 140)
    private String description;
}
