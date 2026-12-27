package org.example.ebankservice.service;

import org.example.ebankservice.dto.NewOperation;
import org.example.ebankservice.entities.BankAccount;
import org.example.ebankservice.entities.OperationType;
import org.example.ebankservice.repository.BankAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Pour la démonstration : enregistre une opération aléatoire toutes les 2 secondes.
 * Les opérations passent par OperationService, donc par les mêmes règles et par Kafka.
 * La simulation s'arrête seule au bout de 3 minutes pour ne pas remplir la base si on l'oublie.
 */
@Service
public class OperationSimulator {
    private static final Logger log = LoggerFactory.getLogger(OperationSimulator.class);
    static final Duration INTERVAL = Duration.ofSeconds(2);
    static final Duration MAX_DURATION = Duration.ofMinutes(3);
    private static final List<String> CREDITS = List.of("Virement reçu", "Dépôt guichet", "Salaire");
    private static final List<String> DEBITS = List.of("Paiement carte", "Retrait DAB", "Facture");

    public record Status(boolean running, int generated, Instant stopsAt) {
    }

    private final OperationService operations;
    private final BankAccountRepository accounts;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "operation-simulator");
        t.setDaemon(true);
        return t;
    });
    private final Random random = new Random();
    private ScheduledFuture<?> task;
    private Instant stopsAt;
    private int generated;

    public OperationSimulator(OperationService operations, BankAccountRepository accounts) {
        this.operations = operations;
        this.accounts = accounts;
    }

    public synchronized Status start() {
        if (!isRunning()) {
            generated = 0;
            stopsAt = Instant.now().plus(MAX_DURATION);
            task = executor.scheduleWithFixedDelay(this::tick, 0, INTERVAL.toMillis(), TimeUnit.MILLISECONDS);
            log.info("Simulation d'opérations démarrée");
        }
        return status();
    }

    public synchronized Status stop() {
        if (task != null) {
            task.cancel(false);
            task = null;
            log.info("Simulation d'opérations arrêtée après {} opérations", generated);
        }
        return status();
    }

    public synchronized Status status() {
        boolean running = isRunning();
        return new Status(running, generated, running ? stopsAt : null);
    }

    private boolean isRunning() {
        return task != null && !task.isDone();
    }

    private void tick() {
        try {
            if (Instant.now().isAfter(stopsAt)) {
                stop();
                return;
            }
            List<BankAccount> all = accounts.findAll();
            if (all.isEmpty()) {
                return;
            }
            BankAccount account = all.get(random.nextInt(all.size()));
            BigDecimal amount = BigDecimal.valueOf(50 + random.nextInt(1951));
            boolean debit = random.nextBoolean() && account.getBalance().compareTo(amount) >= 0;
            OperationType type = debit ? OperationType.DEBIT : OperationType.CREDIT;
            List<String> labels = debit ? DEBITS : CREDITS;
            operations.record(account.getId(), new NewOperation(type, amount, labels.get(random.nextInt(labels.size()))));
            synchronized (this) {
                generated++;
            }
        } catch (RuntimeException e) {
            // ex. le compte vient d'être modifié par le conseiller : on passe à la suivante
            log.debug("Opération simulée ignorée : {}", e.getMessage());
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
