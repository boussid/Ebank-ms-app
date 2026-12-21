package org.example.ebankbot.credit;

import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.URI;

@Configuration
public class CreditMcpSecurity {

    /** Ajoute le jeton du bot aux appels MCP vers credit-service, et seulement à ceux-là. */
    @Bean
    McpSyncHttpClientRequestCustomizer creditTokenCustomizer(
            BotTokenProvider tokens,
            @Value("${spring.ai.mcp.client.streamable-http.connections.credit.url}") URI creditUrl) {
        return (request, method, endpoint, body, context) -> {
            if (creditUrl.getAuthority().equals(endpoint.getAuthority())) {
                request.setHeader("Authorization", "Bearer " + tokens.token());
            }
        };
    }
}
