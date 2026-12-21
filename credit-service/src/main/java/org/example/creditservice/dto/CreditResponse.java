package org.example.creditservice.dto;

import org.example.creditservice.entities.CreditChannel;
import org.example.creditservice.entities.CreditRequest;
import org.example.creditservice.entities.CreditStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record CreditResponse(String reference, Long customerId, BigDecimal amount, Integer durationMonths,
                             CreditChannel channel, CreditStatus status, Instant createdAt,
                             Instant decidedAt, String decisionReason) {

    public static CreditResponse from(CreditRequest c) {
        return new CreditResponse(c.getReference(), c.getCustomerId(), c.getAmount(), c.getDurationMonths(),
                c.getChannel(), c.getStatus(), c.getCreatedAt(), c.getDecidedAt(), c.getDecisionReason());
    }
}
