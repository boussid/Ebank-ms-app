package org.example.ebankservice.service;

import org.example.ebankservice.dto.AccountMonth;
import org.example.ebankservice.dto.NewOperation;
import org.example.ebankservice.entities.BankAccount;
import org.example.ebankservice.entities.Operation;
import org.example.ebankservice.entities.OperationType;
import org.example.ebankservice.events.OperationRecorded;
import org.example.ebankservice.repository.BankAccountRepository;
import org.example.ebankservice.repository.OperationRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OperationService {
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000");

    private final BankAccountRepository accounts;
    private final OperationRepository operations;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public OperationService(BankAccountRepository accounts, OperationRepository operations,
                            ApplicationEventPublisher events, Clock clock) {
        this.accounts = accounts;
        this.operations = operations;
        this.events = events;
        this.clock = clock;
    }

    /** Opération du jour, publiée dans Kafka après validation. */
    @Transactional
    public Operation record(String accountId, NewOperation request) {
        return record(accountId, request, clock.instant(), true);
    }

    /** Historique de démonstration : date choisie par le code, jamais par l'appelant de l'API, et pas d'envoi à Kafka. */
    @Transactional
    public Operation importHistory(String accountId, NewOperation request, Instant date) {
        return record(accountId, request, date, false);
    }

    private Operation record(String accountId, NewOperation request, Instant date, boolean publish) {
        if (request.type() == null) {
            throw new IllegalArgumentException("Le type doit être CREDIT ou DEBIT");
        }
        BigDecimal amount = request.amount();
        if (amount == null || amount.signum() <= 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException("Le montant doit être compris entre 0,01 et 1 000 000");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Le montant ne peut pas avoir plus de deux décimales");
        }
        String description = request.description() == null ? "" : request.description().strip();
        if (description.length() > 140) {
            throw new IllegalArgumentException("Le libellé ne peut pas dépasser 140 caractères");
        }
        BankAccount account = accounts.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
        BigDecimal balance = request.type() == OperationType.CREDIT
                ? account.getBalance().add(amount)
                : account.getBalance().subtract(amount);
        if (balance.signum() < 0) {
            throw new IllegalArgumentException("Solde insuffisant pour ce débit");
        }
        account.setBalance(balance);
        Operation operation = operations.save(Operation.builder().accountId(accountId).type(request.type())
                .amount(amount.setScale(2)).balanceAfter(balance).date(date)
                .description(description.isEmpty() ? null : description).build());
        if (publish) {
            events.publishEvent(new OperationRecorded(operation.getId(), accountId, account.getCustomerId(),
                    operation.getType().name(), operation.getAmount(), balance, date));
        }
        return operation;
    }

    @Transactional(readOnly = true)
    public List<Operation> history(String accountId) {
        if (!accounts.existsById(accountId)) {
            throw new AccountNotFoundException(accountId);
        }
        return operations.findByAccountIdOrderByDateDescIdDesc(accountId);
    }

    /** Comptes ayant au moins une opération dans le mois, avec leur solde au premier jour du mois. */
    @Transactional(readOnly = true)
    public List<AccountMonth> month(YearMonth month, ZoneId zone) {
        Instant from = month.atDay(1).atStartOfDay(zone).toInstant();
        Instant to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant();
        Map<String, List<Operation>> byAccount = new LinkedHashMap<>();
        for (Operation op : operations.findByDateGreaterThanEqualAndDateLessThanOrderByAccountIdAscDateAscIdAsc(from, to)) {
            byAccount.computeIfAbsent(op.getAccountId(), id -> new ArrayList<>()).add(op);
        }
        List<AccountMonth> result = new ArrayList<>();
        byAccount.forEach((accountId, list) -> {
            BankAccount account = accounts.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
            Operation first = list.getFirst();
            BigDecimal opening = first.getType() == OperationType.CREDIT
                    ? first.getBalanceAfter().subtract(first.getAmount())
                    : first.getBalanceAfter().add(first.getAmount());
            result.add(new AccountMonth(accountId, account.getCustomerId(), account.getType(), opening, list));
        });
        return result;
    }
}
