package org.example.ebankbot.credit;

import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CreditMcpSecurity {

    /** Ajoute le jeton du compte de service du bot (rôle BOT) à tous les appels MCP. */
    @Bean
    McpSyncHttpClientRequestCustomizer botTokenCustomizer(BotTokenProvider tokens) {
        return (request, method, endpoint, body, context) -> request.setHeader("Authorization", "Bearer " + tokens.token());
    }
}
