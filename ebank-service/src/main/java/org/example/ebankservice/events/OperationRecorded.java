package org.example.ebankservice.events;

import java.math.BigDecimal;
import java.time.Instant;

/** Événement publié dans Kafka après l'enregistrement d'une opération. */
public record OperationRecorded(Long operationId, String accountId, Long customerId, String type,
                                BigDecimal amount, BigDecimal balanceAfter, Instant date) {
}
