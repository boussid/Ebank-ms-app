package org.example.creditservice.dto;

import java.math.BigDecimal;

public record CreditSubmission(BigDecimal amount, Integer durationMonths) {
}
