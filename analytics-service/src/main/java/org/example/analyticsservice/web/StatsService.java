package org.example.analyticsservice.web;

import org.apache.kafka.streams.KafkaStreams;
import org.apache.kafka.streams.StoreQueryParameters;
import org.apache.kafka.streams.state.KeyValueIterator;
import org.apache.kafka.streams.state.QueryableStoreTypes;
import org.apache.kafka.streams.state.ReadOnlyKeyValueStore;
import org.example.analyticsservice.stream.DailyStats;
import org.example.analyticsservice.stream.OperationStatsTopology;
import org.springframework.kafka.config.StreamsBuilderFactoryBean;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

@Service
public class StatsService {
    private final Supplier<ReadOnlyKeyValueStore<String, DailyStats>> store;

    @org.springframework.beans.factory.annotation.Autowired
    public StatsService(StreamsBuilderFactoryBean streams) {
        this(() -> {
            KafkaStreams kafkaStreams = streams.getKafkaStreams();
            if (kafkaStreams == null || kafkaStreams.state() != KafkaStreams.State.RUNNING) {
                throw new StatsUnavailableException();
            }
            return kafkaStreams.store(StoreQueryParameters.fromNameAndType(
                    OperationStatsTopology.STORE, QueryableStoreTypes.keyValueStore()));
        });
    }

    StatsService(Supplier<ReadOnlyKeyValueStore<String, DailyStats>> store) {
        this.store = store;
    }

    public record Line(String key, long count, java.math.BigDecimal debitTotal, java.math.BigDecimal creditTotal) {
        static Line of(String key, DailyStats s) {
            return new Line(key, s.count(), s.debitTotal(), s.creditTotal());
        }
    }

    public record Stats(LocalDate from, LocalDate to, Line total, java.util.List<Line> accounts, java.util.List<Line> days) {
    }

    /** Période incluse [from, to], facultative ; accountId facultatif. */
    public Stats stats(LocalDate from, LocalDate to, String accountId) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("La date de début doit précéder la date de fin");
        }
        Map<String, DailyStats> byAccount = new TreeMap<>();
        Map<String, DailyStats> byDay = new TreeMap<>();
        DailyStats total = DailyStats.EMPTY;
        try (KeyValueIterator<String, DailyStats> all = store.get().all()) {
            while (all.hasNext()) {
                var entry = all.next();
                String account = OperationStatsTopology.accountOf(entry.key);
                LocalDate day = OperationStatsTopology.dayOf(entry.key);
                if ((accountId != null && !accountId.equals(account)) || (from != null && day.isBefore(from))
                        || (to != null && day.isAfter(to))) {
                    continue;
                }
                byAccount.merge(account, entry.value, DailyStats::plus);
                byDay.merge(day.toString(), entry.value, DailyStats::plus);
                total = total.plus(entry.value);
            }
        } catch (org.apache.kafka.streams.errors.InvalidStateStoreException e) {
            throw new StatsUnavailableException();
        }
        return new Stats(from, to, Line.of("total", total),
                byAccount.entrySet().stream().map(e -> Line.of(e.getKey(), e.getValue())).toList(),
                byDay.entrySet().stream().map(e -> Line.of(e.getKey(), e.getValue())).toList());
    }

    public static class StatsUnavailableException extends RuntimeException {
        StatsUnavailableException() {
            super("Les statistiques sont en cours de chargement. Vérifiez que Kafka est démarré, puis réessayez.");
        }
    }
}
