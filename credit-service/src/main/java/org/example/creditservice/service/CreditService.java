package org.example.creditservice.service;

import org.example.creditservice.dto.CreditDecision;
import org.example.creditservice.dto.CreditStats;
import org.example.creditservice.dto.CreditSubmission;
import org.example.creditservice.entities.CreditChannel;
import org.example.creditservice.entities.CreditRequest;
import org.example.creditservice.entities.CreditStatus;
import org.example.creditservice.exceptions.CreditNotFoundException;
import org.example.creditservice.repository.CreditRequestRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.UUID;

/** Règles communes aux deux canaux de dépôt (Angular et Telegram). */
@Service
public class CreditService {
    private static final int MAX_REASON_LENGTH = 500;

    private final CreditRequestRepository repository;
    private final Clock clock;
    private final BigDecimal minAmount;
    private final BigDecimal maxAmount;
    private final int minDuration;
    private final int maxDuration;

    public CreditService(CreditRequestRepository repository, Clock clock,
                         @Value("${credit.min-amount}") BigDecimal minAmount,
                         @Value("${credit.max-amount}") BigDecimal maxAmount,
                         @Value("${credit.min-duration-months}") int minDuration,
                         @Value("${credit.max-duration-months}") int maxDuration) {
        this.repository = repository;
        this.clock = clock;
        this.minAmount = minAmount;
        this.maxAmount = maxAmount;
        this.minDuration = minDuration;
        this.maxDuration = maxDuration;
    }

    @Transactional
    public CreditRequest submit(Long customerId, CreditSubmission submission, CreditChannel channel) {
        if (customerId == null || customerId <= 0) {
            throw new IllegalArgumentException("Client non identifié");
        }
        BigDecimal amount = submission.amount();
        if (amount == null || amount.compareTo(minAmount) < 0 || amount.compareTo(maxAmount) > 0) {
            throw new IllegalArgumentException("Le montant doit être compris entre " + minAmount + " et " + maxAmount);
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Le montant ne peut pas avoir plus de deux décimales");
        }
        Integer duration = submission.durationMonths();
        if (duration == null || duration < minDuration || duration > maxDuration) {
            throw new IllegalArgumentException("La durée doit être comprise entre " + minDuration + " et " + maxDuration + " mois");
        }
        return repository.save(CreditRequest.builder()
                .reference(newReference())
                .customerId(customerId)
                .amount(amount)
                .durationMonths(duration)
                .channel(channel)
                .status(CreditStatus.EN_ATTENTE)
                .createdAt(clock.instant())
                .build());
    }

    @Transactional
    public CreditRequest decide(String reference, CreditDecision decision) {
        if (decision.status() != CreditStatus.ACCEPTEE && decision.status() != CreditStatus.REFUSEE) {
            throw new IllegalArgumentException("La décision doit être ACCEPTEE ou REFUSEE");
        }
        String reason = decision.reason() == null ? "" : decision.reason().strip();
        if (reason.isEmpty() || reason.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("Le motif est obligatoire (" + MAX_REASON_LENGTH + " caractères maximum)");
        }
        CreditRequest credit = repository.findByReference(reference)
                .orElseThrow(() -> new CreditNotFoundException(reference));
        credit.decide(decision.status(), reason, clock.instant());
        return credit;
    }

    public List<CreditRequest> findForCustomer(Long customerId) {
        return repository.findByCustomerIdOrderByCreatedAtDesc(customerId);
    }

    /** Une demande d'un autre client est signalée comme introuvable. */
    public CreditRequest findForCustomer(Long customerId, String reference) {
        return repository.findByReferenceAndCustomerId(reference, customerId)
                .orElseThrow(() -> new CreditNotFoundException(reference));
    }

    public List<CreditRequest> findAll(CreditStatus status) {
        return status == null ? repository.findAllByOrderByCreatedAtDesc()
                : repository.findByStatusOrderByCreatedAtDesc(status);
    }

    /** Période de dépôt : from et to sont inclus et facultatifs. */
    public CreditStats stats(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("La date de début doit précéder la date de fin");
        }
        List<CreditRequest> credits = repository.findAll().stream()
                .filter(c -> {
                    LocalDate day = LocalDate.ofInstant(c.getCreatedAt(), clock.getZone());
                    return (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to));
                })
                .toList();
        OptionalDouble average = credits.stream()
                .filter(c -> c.getDecidedAt() != null)
                .mapToDouble(c -> Duration.between(c.getCreatedAt(), c.getDecidedAt()).toMillis() / 1000.0)
                .average();
        return new CreditStats(count(credits, CreditStatus.EN_ATTENTE), count(credits, CreditStatus.ACCEPTEE),
                count(credits, CreditStatus.REFUSEE), average.isPresent() ? average.getAsDouble() : null);
    }

    private static long count(List<CreditRequest> credits, CreditStatus status) {
        return credits.stream().filter(c -> c.getStatus() == status).count();
    }

    private String newReference() {
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
        return "CR-" + LocalDate.now(clock).getYear() + "-" + random;
    }
}
