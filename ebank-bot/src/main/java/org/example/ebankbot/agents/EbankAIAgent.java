package org.example.ebankbot.agents;

import org.example.ebankbot.credit.CreditTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
public class EbankAIAgent {
    /** Pour le conseiller : accès aux clients et aux comptes. */
    private final ChatClient advisorClient;
    /** Pour Telegram et Discord : aucun outil, donc aucun accès aux données de la banque. */
    private final ChatClient publicClient;

    public EbankAIAgent(ChatClient.Builder builder, ChatMemory chatMemory, ToolCallbackProvider tools) {
        ToolCallback[] bankTools = Arrays.stream(tools.getToolCallbacks())
                .filter(tool -> CreditTools.NAMES.stream().noneMatch(tool.getToolDefinition().name()::contains))
                .toArray(ToolCallback[]::new);
        MessageChatMemoryAdvisor memory = MessageChatMemoryAdvisor.builder(chatMemory).build();
        this.publicClient = builder.clone()
                .defaultSystem("""
                        Vous êtes l'assistant public de la banque E-Bank. Répondez en français, en quelques phrases.
                        Vous n'avez accès à aucune donnée de client, de compte ou de crédit : dites-le si on vous en demande.
                        Vous ne pouvez ni déposer ni confirmer une demande de crédit. Pour cela, sur Telegram, le client
                        envoie /credit, et /demandes pour suivre ses demandes. N'annoncez jamais qu'une demande est enregistrée.
                        """)
                .defaultAdvisors(memory)
                .build();
        this.advisorClient = builder.clone()
                .defaultSystem("""
                        Vous êtes l'assistant des conseillers de la banque E-Bank. Vous répondez aux questions
                        à propos des clients et des comptes bancaires.
                        Utilisez toujours les outils disponibles pour obtenir les données, n'inventez rien.
                        Répondez en français. Si les outils ne donnent pas la réponse, répondez : JE NE SAIS PAS
                        """)
                .defaultAdvisors(memory)
                .defaultToolCallbacks(bankTools)
                .build();
    }

    public String chatAdvisor(String query, String conversationId) {
        return chat(advisorClient, query, "conseiller-" + conversationId);
    }

    public String chatPublic(String query, String conversationId) {
        return chat(publicClient, query, "public-" + conversationId);
    }

    private static String chat(ChatClient client, String query, String conversationId) {
        return client.prompt()
                .user(user -> user.text("{question}").param("question", query))
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                .call().content();
    }
}
