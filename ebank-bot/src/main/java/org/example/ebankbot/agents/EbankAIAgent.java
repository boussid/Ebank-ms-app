package org.example.ebankbot.agents;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.content.Media;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.stereotype.Service;

import java.util.List;


@Service
public class EbankAIAgent {
    private ChatClient chatClient;

    public EbankAIAgent(ChatClient.Builder chatClient, ChatMemory chatmemory, ToolCallbackProvider tools) {
        this.chatClient = chatClient
                .defaultSystem("""
                        Vous êtes un assistant qui répond aux questions de l'utilisateur
                        à propos des clients et des comptes bancaires.
                        Utilisez toujours les outils disponibles pour obtenir les données, n'inventez rien.
                        Répondez en français. Si les outils ne donnent pas la réponse, répondez : JE NE SAIS PAS
                        """)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatmemory).build())
                .defaultToolCallbacks(tools.getToolCallbacks())
                .build();
    }

    public String chat(String query, String conversationId){
        return chatClient.prompt(query)
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                .call().content();
    }

    public String chat(String query, List<Media> media, String conversationId) {
        if (media == null || media.isEmpty()) return chat(query, conversationId);
        return chatClient.prompt()
                .user(u -> u.text(query).media(media.toArray(new Media[0])))
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                .call().content();
    }
}
