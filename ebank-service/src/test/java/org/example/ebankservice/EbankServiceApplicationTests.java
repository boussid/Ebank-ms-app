package org.example.ebankservice;

import org.example.ebankservice.dto.NewOperation;
import org.example.ebankservice.entities.BankAccount;
import org.example.ebankservice.entities.OperationType;
import org.example.ebankservice.repository.BankAccountRepository;
import org.example.ebankservice.repository.OperationRepository;
import org.example.ebankservice.service.EbankService;
import org.example.ebankservice.service.OperationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"eureka.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:ebank-test", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:1/realms/test"})
@ActiveProfiles("test")
class EbankServiceApplicationTests {
    @Autowired
    EbankService ebank;
    @Autowired
    OperationService operations;
    @Autowired
    OperationRepository operationRepository;
    @Autowired
    BankAccountRepository accounts;
    @Autowired
    WebApplicationContext context;
    @MockitoBean
    KafkaTemplate<String, String> kafka;
    MockMvc mvc;
    String accountId;

    @BeforeEach
    void setUp() {
        operationRepository.deleteAll();
        accounts.deleteAll();
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(new CompletableFuture<>());
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        accountId = ebank.save(BankAccount.builder().type("CURRENT-ACCOUNT").customerId(2).balance(new BigDecimal("100.00")).build()).getId();
    }

    @Test
    void uneOperationMetAJourLeSoldeEtEstPublieeApresValidation() throws Exception {
        mvc.perform(post("/accounts/" + accountId + "/operations").with(role("CONSEILLER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"CREDIT\",\"amount\":50.5,\"description\":\"Virement\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.balanceAfter").value(150.5));
        mvc.perform(post("/accounts/" + accountId + "/operations").with(role("CONSEILLER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"DEBIT\",\"amount\":30}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.balanceAfter").value(120.5));
        assertEquals(new BigDecimal("120.50"), accounts.findById(accountId).orElseThrow().getBalance());
        verify(kafka, times(2)).send(eq("bank-operations"), eq(accountId), anyString());
        mvc.perform(get("/accounts/" + accountId + "/operations").with(role("CONSEILLER")))
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].type").value("DEBIT"));
    }

    @Test
    void uneOperationRefuseeNeChangeRienEtNEstPasPubliee() throws Exception {
        for (String body : new String[]{"{\"type\":\"DEBIT\",\"amount\":100.01}", "{\"type\":\"CREDIT\",\"amount\":-5}",
                "{\"type\":\"CREDIT\",\"amount\":1.234}", "{\"amount\":10}"}) {
            mvc.perform(post("/accounts/" + accountId + "/operations").with(role("CONSEILLER"))
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/accounts/inconnu/operations").with(role("CONSEILLER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"CREDIT\",\"amount\":10}")).andExpect(status().isNotFound());
        assertEquals(new BigDecimal("100.00"), accounts.findById(accountId).orElseThrow().getBalance());
        assertEquals(0, operationRepository.count());
        verifyNoInteractions(kafka);
    }

    @Test
    void lesDonneesDuMoisDonnentLeSoldeDOuverture() throws Exception {
        operations.importHistory(accountId, new NewOperation(OperationType.CREDIT, new BigDecimal("40"), null), Instant.parse("2026-10-30T10:00:00Z"));
        operations.importHistory(accountId, new NewOperation(OperationType.DEBIT, new BigDecimal("25"), null), Instant.parse("2026-11-03T10:00:00Z"));
        operations.importHistory(accountId, new NewOperation(OperationType.CREDIT, new BigDecimal("10"), null), Instant.parse("2026-11-20T10:00:00Z"));
        operations.importHistory(accountId, new NewOperation(OperationType.DEBIT, new BigDecimal("5"), null), Instant.parse("2026-12-02T10:00:00Z"));
        verifyNoInteractions(kafka);

        var month = operations.month(YearMonth.of(2026, 11), ZoneOffset.UTC);
        assertEquals(1, month.size());
        assertEquals(new BigDecimal("140.00"), month.getFirst().openingBalance());
        assertEquals(2, month.getFirst().operations().size());
        mvc.perform(get("/statement-data?month=2026-11&zone=UTC").with(role("BATCH")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].customerId").value(2))
                .andExpect(jsonPath("$[0].operations.length()").value(2));
        mvc.perform(get("/statement-data?month=2026-09").with(role("BATCH"))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void lesDroitsSontAppliques() throws Exception {
        mvc.perform(get("/accounts")).andExpect(status().isUnauthorized());
        mvc.perform(get("/accounts").with(role("CLIENT"))).andExpect(status().isForbidden());
        mvc.perform(post("/accounts/" + accountId + "/operations").with(role("CLIENT")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"CREDIT\",\"amount\":10}")).andExpect(status().isForbidden());
        mvc.perform(get("/statement-data?month=2026-11").with(role("CONSEILLER"))).andExpect(status().isForbidden());
        mvc.perform(post("/mcp").with(role("CONSEILLER"))).andExpect(status().isForbidden());
        mvc.perform(get("/accounts").with(role("CONSEILLER"))).andExpect(status().isOk());
    }

    @Test
    void laSimulationEnregistreDesOperationsPublieesDansKafka() throws Exception {
        mvc.perform(post("/simulation/start").with(role("CLIENT"))).andExpect(status().isForbidden());
        mvc.perform(post("/simulation/start").with(role("CONSEILLER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.running").value(true));
        verify(kafka, timeout(5000).atLeast(2)).send(eq("bank-operations"), eq(accountId), anyString());
        mvc.perform(post("/simulation/stop").with(role("CONSEILLER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.running").value(false));
        long count = operationRepository.count();
        org.junit.jupiter.api.Assertions.assertTrue(count >= 2);
        Thread.sleep(2500);
        assertEquals(count, operationRepository.count());
    }

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
