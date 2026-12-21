package org.example.creditservice.dto;

/** averageDecisionSeconds est null si aucune demande n'a encore été traitée. */
public record CreditStats(long pending, long accepted, long refused, Double averageDecisionSeconds) {
}
