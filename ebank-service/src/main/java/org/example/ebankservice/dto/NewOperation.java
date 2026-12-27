package org.example.ebankservice.dto;

import org.example.ebankservice.entities.OperationType;

import java.math.BigDecimal;

public record NewOperation(OperationType type, BigDecimal amount, String description) {
}
