package org.example.ebankbot.telegram;

import jakarta.annotation.PreDestroy;
import org.example.ebankbot.agents.EbankAIAgent;
import org.example.ebankbot.credit.CreditConversation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
public class TelegramBot implements LongPollingSingleThreadUpdateConsumer {
    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);
    private static final int TELEGRAM_MAX_LENGTH = 4096;
    private static final String CONFIRM = "confirmer:";
    private static final String CANCEL = "annuler:";
    private static final String ERROR = "Désolé, une erreur est survenue. Réessayez plus tard.";

    private final EbankAIAgent agent;
    private final CreditConversation conversation;
    private final String token;
    // Le modèle local est lent : ses réponses ne doivent pas bloquer les commandes
    private final ExecutorService agentExecutor = Executors.newSingleThreadExecutor();
    private TelegramClient telegramClient;
    private TelegramBotsLongPollingApplication botsApplication;

    public TelegramBot(EbankAIAgent agent, CreditConversation conversation, @Value("${telegram.token:}") String token) {
        this.agent = agent;
        this.conversation = conversation;
        this.token = token.trim();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void registerTelegramBot() {
        if (token.isBlank()) {
            log.warn("telegram.token is not set, Telegram bot disabled");
            return;
        }
        try {
            telegramClient = new OkHttpTelegramClient(token);
            botsApplication = new TelegramBotsLongPollingApplication();
            botsApplication.registerBot(token, this);
            log.info("Telegram bot started");
        } catch (Exception e) {
            log.error("Telegram bot disabled: could not start ({}). Check telegram.token (from @BotFather).", e.getMessage());
        }
    }

    @Override
    public void consume(Update update) {
        try {
            if (update.hasCallbackQuery()) {
                onButton(update.getCallbackQuery());
            } else if (update.hasMessage()) {
                onMessage(update.getMessage());
            }
        } catch (Exception e) {
            log.error("Error while handling Telegram update", e);
        }
    }

    private void onMessage(Message message) throws TelegramApiException {
        long chatId = message.getChatId();
        // Dans un groupe, tous les membres partageraient le même chatId, donc la même identité
        if (!message.isUserMessage()) {
            return;
        }
        if (!message.hasText()) {
            send(chatId, "Je ne lis que les messages texte. Envoyez /aide pour voir ce que je peux faire.", null);
            return;
        }
        String text = message.getText();
        Optional<CreditConversation.Answer> answer = conversation.onMessage(chatId, text);
        if (answer.isPresent()) {
            send(chatId, answer.get().text(), answer.get().confirmationId());
        } else {
            agentExecutor.execute(() -> askAgent(chatId, text));
        }
    }

    private void onButton(CallbackQuery query) throws TelegramApiException {
        String data = query.getData();
        if (data == null || query.getMessage() == null || !query.getMessage().isUserMessage()) {
            return;
        }
        long chatId = query.getMessage().getChatId();
        telegramClient.execute(AnswerCallbackQuery.builder().callbackQueryId(query.getId()).build());
        if (data.startsWith(CONFIRM)) {
            send(chatId, conversation.confirm(chatId, data.substring(CONFIRM.length())).text(), null);
        } else if (data.startsWith(CANCEL)) {
            send(chatId, conversation.cancel(chatId, data.substring(CANCEL.length())).text(), null);
        }
    }

    private void askAgent(long chatId, String text) {
        String response;
        try {
            response = agent.chatPublic(text, "telegram-" + chatId);
        } catch (Exception e) {
            log.error("Error while asking the agent", e);
            response = ERROR;
        }
        try {
            send(chatId, response == null || response.isBlank() ? "JE NE SAIS PAS" : response, null);
        } catch (TelegramApiException e) {
            log.error("Error while sending Telegram message", e);
        }
    }

    private void send(long chatId, String text, String confirmationId) throws TelegramApiException {
        for (int i = 0; i < text.length(); i += TELEGRAM_MAX_LENGTH) {
            SendMessage message = SendMessage.builder().chatId(chatId)
                    .text(text.substring(i, Math.min(text.length(), i + TELEGRAM_MAX_LENGTH))).build();
            if (confirmationId != null) {
                message.setReplyMarkup(InlineKeyboardMarkup.builder().keyboardRow(new InlineKeyboardRow(
                        button("Confirmer", CONFIRM + confirmationId), button("Annuler", CANCEL + confirmationId))).build());
            }
            telegramClient.execute(message);
        }
    }

    private static InlineKeyboardButton button(String label, String data) {
        return InlineKeyboardButton.builder().text(label).callbackData(data).build();
    }

    @PreDestroy
    public void stop() throws Exception {
        agentExecutor.shutdownNow();
        if (botsApplication != null) botsApplication.close();
    }
}
