package org.example.analyticsservice.stream;

import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.common.utils.Bytes;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.Consumed;
import org.apache.kafka.streams.kstream.Grouped;
import org.apache.kafka.streams.kstream.KTable;
import org.apache.kafka.streams.kstream.Materialized;
import org.apache.kafka.streams.state.KeyValueStore;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.function.Consumer;

/**
 * Agrège les opérations par compte et par jour, au fil de leur arrivée.
 * Clé du magasin : "idCompte|2026-12-27". Les périodes plus longues sont obtenues en additionnant les jours.
 */
public final class OperationStatsTopology {
    public static final String STORE = "stats-by-account-day";
    private static final String SEPARATOR = "|";

    private OperationStatsTopology() {
    }

    public static KTable<String, DailyStats> define(StreamsBuilder builder, String topic, ZoneId zone, Consumer<String> onUpdate) {
        KTable<String, DailyStats> table = builder.stream(topic, Consumed.with(Serdes.String(), Serdes.String()))
                .mapValues(JsonSerde::parse)
                // Un message illisible ou incomplet est ignoré au lieu de bloquer tout le flux
                .filter((key, event) -> event != null && event.accountId() != null && event.date() != null
                        && event.amount() != null && event.amount().compareTo(BigDecimal.ZERO) > 0
                        && ("DEBIT".equals(event.type()) || "CREDIT".equals(event.type())))
                .groupBy((key, event) -> key(event.accountId(), LocalDate.ofInstant(event.date(), zone)),
                        Grouped.with(Serdes.String(), JsonSerde.of(OperationEvent.class)))
                .aggregate(() -> DailyStats.EMPTY, (key, event, stats) -> stats.add(event),
                        Materialized.<String, DailyStats, KeyValueStore<Bytes, byte[]>>as(STORE)
                                .withKeySerde(Serdes.String())
                                .withValueSerde(JsonSerde.of(DailyStats.class))
                                // Sans cache, chaque opération met à jour le tableau de bord tout de suite
                                .withCachingDisabled());
        table.toStream().foreach((key, stats) -> onUpdate.accept(accountOf(key)));
        return table;
    }

    public static String key(String accountId, LocalDate day) {
        return accountId + SEPARATOR + day;
    }

    public static String accountOf(String key) {
        return key.substring(0, key.lastIndexOf(SEPARATOR));
    }

    public static LocalDate dayOf(String key) {
        return LocalDate.parse(key.substring(key.lastIndexOf(SEPARATOR) + 1));
    }
}
