package org.example.statementservice.entities;

import java.math.BigDecimal;
import java.util.List;

/** Relevé calculé par l'ItemProcessor, avant écriture. */
public record StatementDraft(String accountId, String month, Long customerId, String accountType,
                             BigDecimal openingBalance, BigDecimal closingBalance,
                             BigDecimal totalDebits, BigDecimal totalCredits, List<StatementLine> lines) {
}
