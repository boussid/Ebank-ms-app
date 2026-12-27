package org.example.ebankservice.dto;

import org.example.ebankservice.entities.Operation;

import java.math.BigDecimal;
import java.util.List;

/** Données d'un compte pour un mois : lues par le traitement Spring Batch des relevés. */
public record AccountMonth(String accountId, Long customerId, String accountType, BigDecimal openingBalance,
                           List<Operation> operations) {
}
