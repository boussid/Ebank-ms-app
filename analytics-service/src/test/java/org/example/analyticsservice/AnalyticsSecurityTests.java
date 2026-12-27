package org.example.analyticsservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.kafka.streams.auto-startup=false",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:1/realms/test"})
class AnalyticsSecurityTests {
    @Autowired
    WebApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void seulLeConseillerVoitLesStatistiques() throws Exception {
        mvc.perform(get("/stats")).andExpect(status().isUnauthorized());
        mvc.perform(get("/stats").with(role("CLIENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/stats/stream").with(role("CLIENT"))).andExpect(status().isForbidden());
        // Kafka Streams n'est pas démarré dans ce test : message clair plutôt qu'une erreur 500
        mvc.perform(get("/stats").with(role("CONSEILLER"))).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/stats/stream").with(role("CONSEILLER"))).andExpect(request().asyncStarted());
    }

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
