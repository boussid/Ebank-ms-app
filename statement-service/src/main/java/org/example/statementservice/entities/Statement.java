package org.example.statementservice.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Relevé d'un compte pour un mois. La contrainte d'unicité empêche tout doublon, même en cas de relance. */
@Entity
@Table(name = "bank_statement", uniqueConstraints = @UniqueConstraint(name = "uk_statement_account_month", columnNames = {"account_id", "statement_month"}))
@Getter
@Setter(AccessLevel.PACKAGE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Statement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "account_id", nullable = false, updatable = false)
    private String accountId;
    /** Format AAAA-MM */
    @Column(name = "statement_month", nullable = false, updatable = false, length = 7)
    private String month;
    @Column(nullable = false)
    private Long customerId;
    private String accountType;
    @Column(precision = 15, scale = 2)
    private BigDecimal openingBalance;
    @Column(precision = 15, scale = 2)
    private BigDecimal closingBalance;
    @Column(precision = 15, scale = 2)
    private BigDecimal totalDebits;
    @Column(precision = 15, scale = 2)
    private BigDecimal totalCredits;
    private int operationCount;
    private Instant generatedAt;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "statement_line", joinColumns = @JoinColumn(name = "statement_id"))
    @OrderColumn(name = "position")
    @JsonIgnore
    private List<StatementLine> lines = new ArrayList<>();

    public Statement(String accountId, String month) {
        this.accountId = accountId;
        this.month = month;
    }

    /** Remplace le contenu : relancer le job pour un mois met le relevé à jour au lieu d'en créer un second. */
    public void fill(StatementDraft draft, Instant now) {
        customerId = draft.customerId();
        accountType = draft.accountType();
        openingBalance = draft.openingBalance();
        closingBalance = draft.closingBalance();
        totalDebits = draft.totalDebits();
        totalCredits = draft.totalCredits();
        operationCount = draft.lines().size();
        lines.clear();
        lines.addAll(draft.lines());
        generatedAt = now;
    }
}
