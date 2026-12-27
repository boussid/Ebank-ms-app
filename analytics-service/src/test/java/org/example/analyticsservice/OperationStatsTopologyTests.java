package org.example.analyticsservice;

import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.TestInputTopic;
import org.apache.kafka.streams.TopologyTestDriver;
import org.example.analyticsservice.stream.DailyStats;
import org.example.analyticsservice.stream.OperationStatsTopology;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class OperationStatsTopologyTests {
    private TopologyTestDriver driver;
    private TestInputTopic<String, String> input;
    private final List<String> updates = new ArrayList<>();

    @BeforeEach
    void setUp() {
        StreamsBuilder builder = new StreamsBuilder();
        OperationStatsTopology.define(builder, "bank-operations", ZoneId.of("Europe/Paris"), updates::add);
        Properties props = new Properties();
        props.put("application.id", "test");
        props.put("bootstrap.servers", "dummy:1234");
        driver = new TopologyTestDriver(builder.build(), props);
        input = driver.createInputTopic("bank-operations", new StringSerializer(), new StringSerializer());
    }

    @AfterEach
    void tearDown() {
        driver.close();
    }

    private void send(String account, String type, String amount, String date) {
        input.pipeInput(account, "{\"operationId\":1,\"accountId\":\"" + account + "\",\"customerId\":2,\"type\":\"" + type
                + "\",\"amount\":" + amount + ",\"balanceAfter\":100,\"date\":\"" + date + "\"}");
    }

    @Test
    void lesOperationsSontAgregeesParCompteEtParJour() {
        send("A", "DEBIT", "30.50", "2026-12-27T10:00:00Z");
        send("A", "CREDIT", "100", "2026-12-27T11:00:00Z");
        send("A", "DEBIT", "9.50", "2026-12-28T09:00:00Z");
        send("B", "CREDIT", "5", "2026-12-27T12:00:00Z");
        var store = driver.<String, DailyStats>getKeyValueStore(OperationStatsTopology.STORE);

        DailyStats a27 = store.get(OperationStatsTopology.key("A", LocalDate.of(2026, 12, 27)));
        assertEquals(2, a27.count());
        assertEquals(0, new BigDecimal("30.50").compareTo(a27.debitTotal()));
        assertEquals(0, new BigDecimal("100").compareTo(a27.creditTotal()));
        assertEquals(1, store.get(OperationStatsTopology.key("A", LocalDate.of(2026, 12, 28))).count());
        assertEquals(1, store.get(OperationStatsTopology.key("B", LocalDate.of(2026, 12, 27))).count());
        assertEquals(List.of("A", "A", "A", "B"), updates, "le tableau de bord est prévenu à chaque opération");
    }

    @Test
    void leJourDependDuFuseauDeLaBanque() {
        // 23h30 UTC le 31 décembre = 0h30 le 1er janvier à Paris (UTC+1)
        send("A", "DEBIT", "10", "2026-12-31T23:30:00Z");
        var store = driver.<String, DailyStats>getKeyValueStore(OperationStatsTopology.STORE);
        assertNotNull(store.get(OperationStatsTopology.key("A", LocalDate.of(2027, 1, 1))));
    }

    @Test
    void unMessageInvalideEstIgnoreSansBloquerLeFlux() {
        input.pipeInput("A", "pas du json");
        send("A", "AUTRE", "10", "2026-12-27T10:00:00Z");
        send("A", "DEBIT", "-10", "2026-12-27T10:00:00Z");
        send("A", "DEBIT", "10", "2026-12-27T10:00:00Z");
        var store = driver.<String, DailyStats>getKeyValueStore(OperationStatsTopology.STORE);
        assertEquals(1, store.get(OperationStatsTopology.key("A", LocalDate.of(2026, 12, 27))).count());
    }

    @Test
    void lesStatistiquesDUnePeriodeAdditionnentLesJours() throws Exception {
        send("A", "DEBIT", "10", "2026-12-01T10:00:00Z");
        send("A", "CREDIT", "20", "2026-12-15T10:00:00Z");
        send("B", "DEBIT", "5", "2026-12-15T10:00:00Z");
        send("A", "DEBIT", "1", "2027-01-02T10:00:00Z");
        var store = driver.<String, DailyStats>getKeyValueStore(OperationStatsTopology.STORE);
        Constructor<?> c = Class.forName("org.example.analyticsservice.web.StatsService").getDeclaredConstructor(java.util.function.Supplier.class);
        c.setAccessible(true);
        var service = (org.example.analyticsservice.web.StatsService) c.newInstance((java.util.function.Supplier<?>) () -> store);

        var december = service.stats(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), null);
        assertEquals(3, december.total().count());
        assertEquals(0, new BigDecimal("15").compareTo(december.total().debitTotal()));
        assertEquals(2, december.accounts().size());
        assertEquals(2, december.days().size());
        var onlyA = service.stats(null, null, "A");
        assertEquals(3, onlyA.total().count());
        assertThrows(IllegalArgumentException.class, () -> service.stats(LocalDate.of(2027, 1, 2), LocalDate.of(2027, 1, 1), null));
    }
}
