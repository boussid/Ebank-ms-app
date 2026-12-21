package org.example.ebankbot.credit;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Appelle les outils MCP de credit-service depuis le code, jamais depuis le modèle d'IA :
 * le chatId et les valeurs confirmées par le client ne peuvent donc pas être modifiés par le modèle.
 */
@Component
public class CreditTools implements CreditGateway {
    private static final Logger log = LoggerFactory.getLogger(CreditTools.class);
    private static final String LINK = "lierCompteTelegram";
    private static final String SUBMIT = "deposerDemandeCredit";
    private static final String LIST = "suivreDemandesCredit";
    /** Outils à ne jamais proposer au modèle. */
    public static final Set<String> NAMES = Set.of(LINK, SUBMIT, LIST);

    private final List<McpSyncClient> clients;
    private final JsonMapper mapper = JsonMapper.shared();
    private volatile McpSyncClient creditClient;

    public CreditTools(List<McpSyncClient> clients) {
        this.clients = clients;
    }

    @Override
    public Reply link(long chatId, String code) {
        return call(LINK, Map.of("chatId", chatId, "code", code), "Le service est indisponible. Réessayez dans un instant.");
    }

    @Override
    public Reply submit(long chatId, BigDecimal amount, int months) {
        return call(SUBMIT, Map.of("chatId", chatId, "montant", amount, "dureeMois", months),
                "Le service de crédit ne répond pas. Envoyez /demandes dans un instant pour vérifier si la demande a été enregistrée avant de recommencer.");
    }

    @Override
    public Reply list(long chatId) {
        return call(LIST, Map.of("chatId", chatId), "Le service de crédit est indisponible. Réessayez dans un instant.");
    }

    private Reply call(String tool, Map<String, Object> arguments, String unavailable) {
        try {
            McpSchema.CallToolResult result = execute(new McpSchema.CallToolRequest(tool, arguments));
            if (!Boolean.TRUE.equals(result.isError()) && !result.content().isEmpty()
                    && result.content().getFirst() instanceof McpSchema.TextContent text) {
                JsonNode json = mapper.readTree(text.text());
                return new Reply(json.path("success").asBoolean(false), json.path("message").asString(unavailable));
            }
            log.error("L'outil MCP {} a renvoyé une erreur : {}", tool, result.content());
        } catch (Exception e) {
            log.error("Appel de l'outil MCP {} impossible", tool, e);
        }
        return new Reply(false, unavailable);
    }

    /**
     * Après un redémarrage de credit-service, le premier appel échoue car l'ancienne session n'existe plus.
     * Le dépôt n'est jamais relancé automatiquement, pour ne pas risquer de créer deux demandes.
     */
    private McpSchema.CallToolResult execute(McpSchema.CallToolRequest request) {
        try {
            return client().callTool(request);
        } catch (RuntimeException e) {
            if (request.name().equals(SUBMIT)) {
                throw e;
            }
            return client().callTool(request);
        }
    }

    private McpSyncClient client() {
        if (creditClient == null) {
            creditClient = clients.stream()
                    .filter(c -> c.listTools().tools().stream().anyMatch(t -> t.name().equals(SUBMIT)))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Aucun serveur MCP ne propose " + SUBMIT));
        }
        return creditClient;
    }
}
