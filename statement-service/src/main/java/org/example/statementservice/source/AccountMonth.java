package org.example.statementservice.source;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Un compte et ses opérations du mois, tels que renvoyés par ebank-service. */
public record AccountMonth(String accountId, Long customerId, String accountType, BigDecimal openingBalance,
                           List<OperationLine> operations) {

    public record OperationLine(Long id, String type, BigDecimal amount, BigDecimal balanceAfter, Instant date,
                                String description) {
    }
}
