package org.example.statementservice.batch;

import org.example.statementservice.entities.Statement;
import org.example.statementservice.entities.StatementDraft;
import org.example.statementservice.entities.StatementLine;
import org.example.statementservice.repository.StatementRepository;
import org.example.statementservice.source.AccountMonth;
import org.example.statementservice.source.OperationSource;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.batch.infrastructure.item.ItemReader;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.Iterator;

@Configuration
public class StatementJobConfig {
    public static final String JOB = "monthlyStatementJob";
    public static final String MONTH = "month";

    @Bean
    Job monthlyStatementJob(JobRepository jobRepository, Step statementStep) {
        return new JobBuilder(JOB, jobRepository).start(statementStep).build();
    }

    @Bean
    Step statementStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                       ItemReader<AccountMonth> accountReader, ItemProcessor<AccountMonth, StatementDraft> statementProcessor,
                       ItemWriter<StatementDraft> statementWriter) {
        return new StepBuilder("statementStep", jobRepository)
                .<AccountMonth, StatementDraft>chunk(20)
                .transactionManager(transactionManager)
                .reader(accountReader)
                .processor(statementProcessor)
                .writer(statementWriter)
                .build();
    }

    /** Lecture : les comptes ayant au moins une opération dans le mois passé en paramètre, avec leurs opérations. */
    @Bean
    @StepScope
    ItemReader<AccountMonth> accountReader(OperationSource source, @Value("#{jobParameters['month']}") String month) {
        return new ItemReader<>() {
            private Iterator<AccountMonth> accounts;

            @Override
            public AccountMonth read() {
                if (accounts == null) {
                    accounts = source.accountsWithOperations(YearMonth.parse(month)).iterator();
                }
                return accounts.hasNext() ? accounts.next() : null;
            }
        };
    }

    /** Traitement : totaux des débits et des crédits, soldes d'ouverture et de clôture. */
    @Bean
    @StepScope
    ItemProcessor<AccountMonth, StatementDraft> statementProcessor(@Value("#{jobParameters['month']}") String month) {
        return account -> StatementCalculator.compute(account, month);
    }

    /** Écriture : un seul relevé par compte et par mois ; une relance met à jour le relevé existant. */
    @Bean
    ItemWriter<StatementDraft> statementWriter(StatementRepository repository, Clock clock) {
        return chunk -> {
            for (StatementDraft draft : chunk) {
                Statement statement = repository.findByAccountIdAndMonth(draft.accountId(), draft.month())
                        .orElseGet(() -> new Statement(draft.accountId(), draft.month()));
                statement.fill(draft, clock.instant());
                repository.save(statement);
            }
        };
    }

    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }

    public static final class StatementCalculator {
        private StatementCalculator() {
        }

        public static StatementDraft compute(AccountMonth account, String month) {
            BigDecimal debits = BigDecimal.ZERO;
            BigDecimal credits = BigDecimal.ZERO;
            BigDecimal balance = account.openingBalance();
            java.util.List<StatementLine> lines = new java.util.ArrayList<>();
            for (AccountMonth.OperationLine op : account.operations()) {
                if ("DEBIT".equals(op.type())) {
                    debits = debits.add(op.amount());
                    balance = balance.subtract(op.amount());
                } else {
                    credits = credits.add(op.amount());
                    balance = balance.add(op.amount());
                }
                // Le solde recalculé doit correspondre à celui enregistré par la banque
                if (balance.compareTo(op.balanceAfter()) != 0) {
                    throw new IllegalStateException("Solde incohérent pour le compte " + account.accountId() + ", opération " + op.id());
                }
                lines.add(new StatementLine(op.date(), op.type(), op.amount(), op.balanceAfter(), op.description()));
            }
            return new StatementDraft(account.accountId(), month, account.customerId(), account.accountType(),
                    account.openingBalance(), balance, debits, credits, lines);
        }
    }
}
