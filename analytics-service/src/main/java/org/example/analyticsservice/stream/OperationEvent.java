package org.example.analyticsservice.stream;

import java.math.BigDecimal;
import java.time.Instant;

/** Événement publié par ebank-service. */
public record OperationEvent(Long operationId, String accountId, Long customerId, String type,
                             BigDecimal amount, BigDecimal balanceAfter, Instant date) {
}
