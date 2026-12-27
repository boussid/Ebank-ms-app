package org.example.statementservice.batch;

import org.example.statementservice.repository.StatementRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;

@Service
public class StatementJobService {
    private static final Logger log = LoggerFactory.getLogger(StatementJobService.class);

    private final JobOperator jobOperator;
    private final Job job;
    private final StatementRepository statements;
    private final Clock clock;
    private final ZoneId zone;

    public StatementJobService(JobOperator jobOperator, Job monthlyStatementJob, StatementRepository statements, Clock clock,
                               @Value("${ebank.statements.zone}") ZoneId zone) {
        this.jobOperator = jobOperator;
        this.job = monthlyStatementJob;
        this.statements = statements;
        this.clock = clock;
        this.zone = zone;
    }

    public record JobResult(String month, String status, long statements, long created, long updated) {
    }

    /** Une exécution à la fois : deux lancements simultanés pour le même mois ne peuvent pas se gêner. */
    public synchronized JobResult run(YearMonth month) throws Exception {
        if (month.isAfter(YearMonth.now(clock.withZone(zone)))) {
            throw new IllegalArgumentException("Impossible de générer les relevés d'un mois futur");
        }
        long before = statements.countByMonth(month.toString());
        JobExecution execution = jobOperator.start(job, new JobParametersBuilder()
                .addString(StatementJobConfig.MONTH, month.toString())
                // Rend chaque lancement unique : relancer le même mois est autorisé, l'écriture évite les doublons
                .addLong("runAt", clock.millis())
                .toJobParameters());
        long after = statements.countByMonth(month.toString());
        long written = execution.getStepExecutions().stream().mapToLong(StepExecution::getWriteCount).sum();
        if (execution.getStatus() != BatchStatus.COMPLETED) {
            log.error("Génération des relevés de {} : {}", month, execution.getAllFailureExceptions());
        }
        return new JobResult(month.toString(), execution.getStatus().name(), after, after - before, written - (after - before));
    }

    /** Planification mensuelle : le 1er de chaque mois à 3 h, relevés du mois précédent. */
    @Scheduled(cron = "0 0 3 1 * *", zone = "${ebank.statements.zone}")
    public void monthly() throws Exception {
        JobResult result = run(YearMonth.now(clock.withZone(zone)).minusMonths(1));
        log.info("Relevés mensuels générés : {}", result);
    }
}
