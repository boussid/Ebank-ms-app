package org.example.creditservice.mcp;

import org.example.creditservice.dto.CreditSubmission;
import org.example.creditservice.entities.CreditChannel;
import org.example.creditservice.entities.CreditRequest;
import org.example.creditservice.entities.CreditStatus;
import org.example.creditservice.service.CreditService;
import org.example.creditservice.service.TelegramLinkService;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Outils réservés au bot (rôle BOT, voir SecurityConfig).
 * Le client n'est jamais désigné par l'appelant : il est retrouvé à partir du compte Telegram associé.
 */
@Component
public class CreditMcpTools {
    private final CreditService credits;
    private final TelegramLinkService links;

    public CreditMcpTools(CreditService credits, TelegramLinkService links) {
        this.credits = credits;
        this.links = links;
    }

    public record ToolReply(boolean success, String message) {
    }

    @McpTool(description = "Associe un compte Telegram au client qui a créé le code dans E-Bank")
    public ToolReply lierCompteTelegram(@McpToolParam(description = "Identifiant du chat Telegram") Long chatId,
                                        @McpToolParam(description = "Code à usage unique") String code) {
        return reply(() -> {
            links.link(chatId, code);
            return "Votre compte Telegram est associé à E-Bank. Envoyez /credit pour demander un crédit.";
        });
    }

    @McpTool(description = "Dépose une demande de crédit déjà confirmée par le client")
    public ToolReply deposerDemandeCredit(@McpToolParam(description = "Identifiant du chat Telegram") Long chatId,
                                          @McpToolParam(description = "Montant en DH") BigDecimal montant,
                                          @McpToolParam(description = "Durée en mois") Integer dureeMois) {
        return reply(() -> {
            CreditRequest credit = credits.submit(links.requireCustomerId(chatId),
                    new CreditSubmission(montant, dureeMois), CreditChannel.TELEGRAM);
            return "Votre demande est enregistrée.\nRéférence : " + credit.getReference() + "\nStatut : En attente";
        });
    }

    @McpTool(description = "Donne le statut des demandes de crédit du client associé à ce compte Telegram")
    public ToolReply suivreDemandesCredit(@McpToolParam(description = "Identifiant du chat Telegram") Long chatId) {
        return reply(() -> {
            List<CreditRequest> list = credits.findForCustomer(links.requireCustomerId(chatId));
            if (list.isEmpty()) {
                return "Vous n'avez pas encore de demande. Envoyez /credit pour en déposer une.";
            }
            String text = list.stream().limit(10).map(CreditMcpTools::describe).collect(Collectors.joining("\n\n"));
            return list.size() > 10 ? text + "\n\nSeules vos 10 dernières demandes sont affichées." : text;
        });
    }

    private static String describe(CreditRequest c) {
        String text = c.getReference() + "\n" + c.getAmount().stripTrailingZeros().toPlainString() + " DH sur "
                + c.getDurationMonths() + " mois\nStatut : " + label(c.getStatus());
        return c.getDecisionReason() == null ? text : text + "\nMotif : " + c.getDecisionReason();
    }

    private static String label(CreditStatus status) {
        return switch (status) {
            case EN_ATTENTE -> "En attente";
            case ACCEPTEE -> "Acceptée";
            case REFUSEE -> "Refusée";
        };
    }

    private static ToolReply reply(Supplier<String> action) {
        try {
            return new ToolReply(true, action.get());
        } catch (IllegalArgumentException | IllegalStateException e) {
            return new ToolReply(false, e.getMessage());
        }
    }
}
