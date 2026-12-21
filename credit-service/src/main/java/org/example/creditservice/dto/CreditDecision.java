package org.example.creditservice.dto;

import org.example.creditservice.entities.CreditStatus;

/** status : ACCEPTEE ou REFUSEE. Le motif est obligatoire dans les deux cas. */
public record CreditDecision(CreditStatus status, String reason) {
}
