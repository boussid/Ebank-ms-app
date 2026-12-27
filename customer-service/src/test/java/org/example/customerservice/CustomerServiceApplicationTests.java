package org.example.customerservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"eureka.client.enabled=false",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:1/realms/test"})
class CustomerServiceApplicationTests {
    @Autowired
    WebApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void lesClientsSontProtegesSansPasserParLaPasserelle() throws Exception {
        mvc.perform(get("/customers")).andExpect(status().isUnauthorized());
        mvc.perform(get("/customers").with(role("CLIENT"))).andExpect(status().isForbidden());
        mvc.perform(post("/customers").with(role("BOT")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"x\",\"email\":\"x@x\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/mcp").with(role("CONSEILLER"))).andExpect(status().isForbidden());
        mvc.perform(get("/customers").with(role("CONSEILLER"))).andExpect(status().isOk());
        mvc.perform(get("/customers/1").with(role("BOT"))).andExpect(status().isOk());
    }

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
