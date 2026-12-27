package org.example.creditservice;

import org.example.creditservice.config.SecurityConfig;
import org.example.creditservice.dto.CreditDecision;
import org.example.creditservice.dto.CreditStats;
import org.example.creditservice.dto.CreditSubmission;
import org.example.creditservice.entities.CreditChannel;
import org.example.creditservice.entities.CreditRequest;
import org.example.creditservice.entities.CreditStatus;
import org.example.creditservice.mcp.CreditMcpTools;
import org.example.creditservice.repository.CreditRequestRepository;
import org.example.creditservice.service.CreditService;
import org.example.creditservice.service.TelegramLinkService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.datasource.url=jdbc:h2:mem:credit-test", "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:1/realms/test"})
class CreditServiceApplicationTests {
    @Autowired
    CreditService service;
    @Autowired
    CreditRequestRepository repository;
    @Autowired
    CreditMcpTools tools;
    @Autowired
    TelegramLinkService links;
    @Autowired
    MutableClock clock;
    @Autowired
    WebApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        clock.now = Instant.parse("2026-12-01T10:00:00Z");
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void depotRecoitReferenceEtStatutEnAttente() throws Exception {
        mvc.perform(post("/credits").with(client(1)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":20000,\"durationMonths\":24}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").isNotEmpty())
                .andExpect(jsonPath("$.status").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.channel").value("ANGULAR"));
        assertEquals(1, repository.count());
    }

    @Test
    void depotInvalideEstRefuseEtNonEnregistre() throws Exception {
        for (String body : new String[]{"{\"amount\":-5,\"durationMonths\":24}", "{\"durationMonths\":24}",
                "{\"amount\":20000,\"durationMonths\":1}", "{\"amount\":20000.123,\"durationMonths\":24}"}) {
            mvc.perform(post("/credits").with(client(1)).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(0, repository.count());
    }

    @Test
    void unClientNeVoitQueSesDemandes() throws Exception {
        String reference = submit(1L, CreditChannel.TELEGRAM).getReference();
        mvc.perform(get("/credits/mine/" + reference).with(client(1))).andExpect(status().isOk());
        mvc.perform(get("/credits/mine/" + reference).with(client(2))).andExpect(status().isNotFound());
        mvc.perform(get("/credits/mine").with(client(2))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void uneDemandeTraiteeConserveSaDecision() throws Exception {
        String url = "/credits/" + submit(1L, CreditChannel.ANGULAR).getReference() + "/decision";
        mvc.perform(post(url).with(conseiller()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACCEPTEE\",\"reason\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(url).with(conseiller()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"EN_ATTENTE\",\"reason\":\"x\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(url).with(conseiller()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACCEPTEE\",\"reason\":\"Dossier solide\"}"))
                .andExpect(status().isOk());
        mvc.perform(post(url).with(conseiller()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REFUSEE\",\"reason\":\"Autre avis\"}"))
                .andExpect(status().isConflict());

        CreditRequest saved = repository.findAll().getFirst();
        assertEquals(CreditStatus.ACCEPTEE, saved.getStatus());
        assertEquals("Dossier solide", saved.getDecisionReason());
        assertNotNull(saved.getDecidedAt());
    }

    @Test
    void statistiquesDesDeuxCanauxAvecPeriode() throws Exception {
        String accepted = submit(1L, CreditChannel.ANGULAR).getReference();
        String refused = submit(1L, CreditChannel.TELEGRAM).getReference();
        clock.advance(Duration.ofHours(1));
        service.decide(accepted, new CreditDecision(CreditStatus.ACCEPTEE, "ok"));
        clock.advance(Duration.ofHours(2));
        service.decide(refused, new CreditDecision(CreditStatus.REFUSEE, "non"));
        clock.advance(Duration.ofDays(10));
        submit(2L, CreditChannel.TELEGRAM);

        assertEquals(new CreditStats(1, 1, 1, 7200.0), service.stats(null, null));
        assertEquals(new CreditStats(0, 1, 1, 7200.0), service.stats(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1)));
        assertEquals(new CreditStats(1, 0, 0, null), service.stats(LocalDate.of(2026, 12, 2), null));
        mvc.perform(get("/credits/stats?from=2026-12-01&to=2026-12-31").with(conseiller()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pending").value(1));
        mvc.perform(get("/credits?status=EN_ATTENTE").with(conseiller())).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void sansJetonToutEstRefuse() throws Exception {
        mvc.perform(get("/credits")).andExpect(status().isUnauthorized());
        mvc.perform(get("/credits/mine")).andExpect(status().isUnauthorized());
        mvc.perform(post("/credits").contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":20000,\"durationMonths\":24}")).andExpect(status().isUnauthorized());
    }

    @Test
    void unClientNePeutNiDeciderNiVoirLeTableauDeBord() throws Exception {
        String reference = submit(1L, CreditChannel.ANGULAR).getReference();
        mvc.perform(post("/credits/" + reference + "/decision").with(client(1)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACCEPTEE\",\"reason\":\"Pour moi\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/credits/stats").with(client(1))).andExpect(status().isForbidden());
        mvc.perform(get("/credits").with(client(1))).andExpect(status().isForbidden());
        assertEquals(CreditStatus.EN_ATTENTE, repository.findAll().getFirst().getStatus());
    }

    @Test
    void unConseillerNePeutPasDeposer() throws Exception {
        mvc.perform(post("/credits").with(conseiller()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":20000,\"durationMonths\":24}")).andExpect(status().isForbidden());
    }

    @Test
    void depotTelegramRattacheAuClientQuiACreeLeCode() throws Exception {
        long chat = 555L;
        assertFalse(tools.deposerDemandeCredit(chat, new BigDecimal("30000"), 24).success());
        assertEquals(0, repository.count());

        String code = links.createCode(2L).getCode();
        assertTrue(tools.lierCompteTelegram(chat, code.toLowerCase()).success());
        assertFalse(tools.lierCompteTelegram(777L, code).success(), "le code ne sert qu'une fois");

        assertTrue(tools.deposerDemandeCredit(chat, new BigDecimal("30000"), 24).success());
        CreditRequest saved = repository.findAll().getFirst();
        assertEquals(2L, saved.getCustomerId());
        assertEquals(CreditChannel.TELEGRAM, saved.getChannel());
        assertTrue(tools.suivreDemandesCredit(chat).message().contains(saved.getReference()));
        mvc.perform(get("/credits/mine/" + saved.getReference()).with(client(2))).andExpect(status().isOk());
        assertFalse(tools.deposerDemandeCredit(chat, new BigDecimal("5"), 24).success());

        links.unlink(2L);
        assertFalse(tools.suivreDemandesCredit(chat).success());
    }

    @Test
    void unCodeExpireEstRefuse() {
        String code = links.createCode(2L).getCode();
        clock.advance(Duration.ofMinutes(11));
        assertFalse(tools.lierCompteTelegram(555L, code).success());
    }

    @Test
    void lesOutilsMcpSontReservesAuBot() throws Exception {
        mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/mcp").with(client(1)).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        mvc.perform(post("/mcp").with(conseiller()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        mvc.perform(post("/telegram/link-code").with(conseiller())).andExpect(status().isForbidden());
        mvc.perform(post("/telegram/link-code").with(client(1))).andExpect(status().isOk());
    }

    private static RequestPostProcessor client(long customerId) {
        return jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of("CLIENT"))).claim("customer_id", customerId))
                .authorities(SecurityConfig::realmRoles);
    }

    private static RequestPostProcessor conseiller() {
        return jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of("CONSEILLER"))))
                .authorities(SecurityConfig::realmRoles);
    }

    private CreditRequest submit(Long customerId, CreditChannel channel) {
        return service.submit(customerId, new CreditSubmission(new BigDecimal("20000"), 24), channel);
    }

    static class MutableClock extends Clock {
        Instant now = Instant.EPOCH;

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @TestConfiguration
    static class TestClock {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock();
        }
    }
}
