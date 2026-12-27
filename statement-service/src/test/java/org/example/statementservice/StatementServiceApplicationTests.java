package org.example.statementservice;

import org.example.statementservice.batch.StatementJobService;
import org.example.statementservice.entities.Statement;
import org.example.statementservice.repository.StatementRepository;
import org.example.statementservice.source.AccountMonth;
import org.example.statementservice.source.AccountMonth.OperationLine;
import org.example.statementservice.source.OperationSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.datasource.url=jdbc:h2:mem:statement-test",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:1/realms/test",
        "ebank.keycloak.token-url=http://localhost:1/token"})
class StatementServiceApplicationTests {
    static final YearMonth NOVEMBER = YearMonth.of(2026, 11);
    static final List<AccountMonth> DATA = new ArrayList<>();

    @TestConfiguration
    static class FakeEbank {
        @Bean
        @Primary
        OperationSource fakeSource() {
            return month -> month.equals(NOVEMBER) ? List.copyOf(DATA) : List.of();
        }
    }

    @Autowired
    StatementJobService jobs;
    @Autowired
    StatementRepository statements;
    @Autowired
    WebApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        statements.deleteAll();
        DATA.clear();
        DATA.add(new AccountMonth("compte-adam", 2L, "CURRENT-ACCOUNT", new BigDecimal("100.00"), List.of(
                op(1, "DEBIT", "25.00", "75.00", "2026-11-03T10:00:00Z"),
                op(2, "CREDIT", "10.50", "85.50", "2026-11-20T10:00:00Z"))));
        DATA.add(new AccountMonth("compte-hiba", 3L, "SAVING-ACCOUNT", new BigDecimal("0.00"), List.of(
                op(3, "CREDIT", "50.00", "50.00", "2026-11-05T10:00:00Z"))));
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    static OperationLine op(long id, String type, String amount, String after, String date) {
        return new OperationLine(id, type, new BigDecimal(amount), new BigDecimal(after), Instant.parse(date), "Opération " + id);
    }

    @Test
    void leJobCalculeLesRelevesEtUneRelanceNeCreePasDeDoublon() throws Exception {
        var first = jobs.run(NOVEMBER);
        assertEquals(new StatementJobService.JobResult("2026-11", "COMPLETED", 2, 2, 0), first);
        Statement adam = statements.findByAccountIdAndMonth("compte-adam", "2026-11").orElseThrow();
        assertEquals(0, new BigDecimal("100.00").compareTo(adam.getOpeningBalance()));
        assertEquals(0, new BigDecimal("85.50").compareTo(adam.getClosingBalance()));
        assertEquals(0, new BigDecimal("25.00").compareTo(adam.getTotalDebits()));
        assertEquals(0, new BigDecimal("10.50").compareTo(adam.getTotalCredits()));
        assertEquals(2, adam.getLines().size());

        var second = jobs.run(NOVEMBER);
        assertEquals(new StatementJobService.JobResult("2026-11", "COMPLETED", 2, 0, 2), second);
        assertEquals(2, statements.count());
        assertEquals(adam.getId(), statements.findByAccountIdAndMonth("compte-adam", "2026-11").orElseThrow().getId());
    }

    @Test
    void uneRelanceApresUneNouvelleOperationMetLeReleveAJour() throws Exception {
        jobs.run(NOVEMBER);
        var lines = new ArrayList<>(DATA.getFirst().operations());
        lines.add(op(4, "DEBIT", "5.50", "80.00", "2026-11-28T10:00:00Z"));
        DATA.set(0, new AccountMonth("compte-adam", 2L, "CURRENT-ACCOUNT", new BigDecimal("100.00"), lines));
        jobs.run(NOVEMBER);
        Statement adam = statements.findByAccountIdAndMonth("compte-adam", "2026-11").orElseThrow();
        assertEquals(3, adam.getLines().size());
        assertEquals(0, new BigDecimal("80.00").compareTo(adam.getClosingBalance()));
        assertEquals(2, statements.count());
    }

    @Test
    void desDonneesIncoherentesFontEchouerLeJobSansRienEcrire() throws Exception {
        DATA.set(1, new AccountMonth("compte-hiba", 3L, "SAVING-ACCOUNT", BigDecimal.ZERO,
                List.of(op(3, "CREDIT", "50.00", "999.00", "2026-11-05T10:00:00Z"))));
        var result = jobs.run(NOVEMBER);
        assertEquals("FAILED", result.status());
        assertEquals(0, statements.count());
        assertThrows(IllegalArgumentException.class, () -> jobs.run(YearMonth.now().plusMonths(1)));
    }

    @Test
    void chaqueClientNeVoitQueSesReleves() throws Exception {
        mvc.perform(post("/statements/generate?month=2026-11").with(client(2))).andExpect(status().isForbidden());
        mvc.perform(post("/statements/generate?month=2026-11").with(conseiller()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.created").value(2));
        Long adam = statements.findByAccountIdAndMonth("compte-adam", "2026-11").orElseThrow().getId();

        mvc.perform(get("/statements/mine").with(client(2))).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].accountId").value("compte-adam"));
        mvc.perform(get("/statements/" + adam).with(client(3))).andExpect(status().isNotFound());
        mvc.perform(get("/statements/" + adam + "/download").with(client(3))).andExpect(status().isNotFound());
        mvc.perform(get("/statements/" + adam).with(client(2))).andExpect(jsonPath("$.lines.length()").value(2));
        mvc.perform(get("/statements/" + adam + "/download").with(client(2))).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("releve-2026-11")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Solde de clôture;85.50")));
        mvc.perform(get("/statements?month=2026-11").with(client(2))).andExpect(status().isForbidden());
        mvc.perform(get("/statements?month=2026-11").with(conseiller())).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/statements/" + adam).with(conseiller())).andExpect(status().isOk());
        mvc.perform(get("/statements/mine")).andExpect(status().isUnauthorized());
    }

    private static RequestPostProcessor client(long customerId) {
        return jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of("CLIENT"))).claim("customer_id", customerId))
                .authorities(org.example.statementservice.config.SecurityConfig::realmRoles);
    }

    private static RequestPostProcessor conseiller() {
        return jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of("CONSEILLER"))))
                .authorities(org.example.statementservice.config.SecurityConfig::realmRoles);
    }
}
