package org.example.ebankbot.controllers;

import org.example.ebankbot.agents.EbankAIAgent;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Assistant du conseiller : la passerelle réserve cette adresse au rôle CONSEILLER. */
@RestController
public class EbankChatobtController {
    private EbankAIAgent ebankAIAgent;

    public EbankChatobtController(EbankAIAgent ebankAIAgent) {
        this.ebankAIAgent = ebankAIAgent;
    }

    @GetMapping(value = "/chat", produces = MediaType.TEXT_PLAIN_VALUE + ";charset=UTF-8")
    public String chat(
            @RequestParam(name = "query", defaultValue = "bonjour") String query,
            @RequestParam(name = "conversationId", defaultValue = "default") String conversationId) {
        return ebankAIAgent.chatAdvisor(query, conversationId);
    }
}
