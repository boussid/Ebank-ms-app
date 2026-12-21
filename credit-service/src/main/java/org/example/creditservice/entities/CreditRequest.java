package org.example.creditservice.entities;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class CreditRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, updatable = false)
    private String reference;
    @Column(nullable = false, updatable = false)
    private Long customerId;
    @Column(nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false, updatable = false)
    private Integer durationMonths;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private CreditChannel channel;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CreditStatus status;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    private Instant decidedAt;
    @Column(length = 500)
    private String decisionReason;
    // Empêche deux conseillers de traiter la même demande en même temps
    @Version
    private Long version;

    public void decide(CreditStatus decision, String reason, Instant when) {
        if (status != CreditStatus.EN_ATTENTE) {
            throw new IllegalStateException("La demande " + reference + " a déjà été traitée");
        }
        this.status = decision;
        this.decisionReason = reason;
        this.decidedAt = when;
    }
}
