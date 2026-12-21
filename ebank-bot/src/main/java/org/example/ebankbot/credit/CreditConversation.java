package org.example.ebankbot.credit;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dépôt d'un crédit par messages. Le brouillon reste en mémoire dans le bot :
 * rien n'est transmis à credit-service avant la confirmation explicite du client.
 */
@Component
public class CreditConversation {
    private static final Duration DRAFT_VALIDITY = Duration.ofMinutes(15);
    private static final Pattern DURATION = Pattern.compile("(\\d{1,3})\\s*(mois|ans?|annees?)\\b");
    private static final Pattern AMOUNT = Pattern.compile("(\\d{1,3}(?:[ .,]\\d{3})+|\\d+)(?:[.,](\\d{1,2}))?(?!\\d)\\s*(k\\b|mille\\b)?");
    private static final Pattern CREDIT_WORD = Pattern.compile("\\b(credit|pret|emprunt|emprunter)\\b");
    private static final Pattern REQUEST_WORD = Pattern.compile("\\b(veux|voudrais|aimerais|souhaite|demander?|besoin|obtenir|deposer|emprunter)\\b");
    private static final String HELP = """
            Bonjour, je suis l'assistant E-Bank.

            /credit : demander un crédit
            /demandes : suivre vos demandes
            /annuler : abandonner la demande en cours
            /lier CODE : associer votre compte (code à créer sur le site E-Bank, menu Telegram)""";

    /** confirmationId est présent quand le message doit afficher les boutons Confirmer et Annuler. */
    public record Answer(String text, String confirmationId) {
        Answer(String text) {
            this(text, null);
        }
    }

    private record Draft(String id, BigDecimal amount, Integer months, Instant expiresAt) {
        boolean complete() {
            return amount != null && months != null;
        }
    }

    private final Map<Long, Draft> drafts = new ConcurrentHashMap<>();
    private final CreditGateway credits;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public CreditConversation(CreditGateway credits) {
        this(credits, Clock.systemUTC());
    }

    CreditConversation(CreditGateway credits, Clock clock) {
        this.credits = credits;
        this.clock = clock;
    }

    /** Renvoie une réponse vide si le message ne concerne pas les crédits. */
    public Optional<Answer> onMessage(long chatId, String message) {
        String text = normalize(message);
        String command = text.split("\\s+", 2)[0].replaceFirst("@.*", "");
        switch (command) {
            case "/start", "/aide", "/help" -> {
                return answer(HELP);
            }
            case "/lier" -> {
                String[] parts = message.strip().split("\\s+");
                return answer(parts.length == 2 ? credits.link(chatId, parts[1]).message() : "Envoyez /lier suivi de votre code, par exemple : /lier AB23CD45");
            }
            case "/demandes" -> {
                return answer(credits.list(chatId).message());
            }
            case "/annuler" -> {
                return answer(drafts.remove(chatId) == null ? "Vous n'avez pas de demande en cours." : "Demande abandonnée. Rien n'a été enregistré.");
            }
            case "/credit" -> {
                return Optional.of(start(chatId, text.substring("/credit".length())));
            }
            default -> {
                Draft draft = current(chatId);
                if (draft != null) {
                    if (draft.complete() && text.matches("(oui )?je confirme[ .!]*")) {
                        return Optional.of(confirm(chatId, draft.id()));
                    }
                    return Optional.of(update(chatId, draft, text));
                }
                boolean wantsCredit = CREDIT_WORD.matcher(text).find()
                        && (REQUEST_WORD.matcher(text).find() || DURATION.matcher(text).find());
                return wantsCredit ? Optional.of(start(chatId, text)) : Optional.empty();
            }
        }
    }

    /** Ne dépose que le récapitulatif affiché : un ancien bouton ou un double clic n'a aucun effet. */
    public Answer confirm(long chatId, String confirmationId) {
        Draft draft = current(chatId);
        if (draft == null || !draft.complete() || !draft.id().equals(confirmationId) || !drafts.remove(chatId, draft)) {
            return new Answer("Ce récapitulatif n'est plus valable. Envoyez /credit pour recommencer, ou /demandes pour voir vos demandes.");
        }
        return new Answer(credits.submit(chatId, draft.amount(), draft.months()).message());
    }

    public Answer cancel(long chatId, String confirmationId) {
        Draft draft = current(chatId);
        if (draft == null || !draft.id().equals(confirmationId)) {
            return new Answer("Ce récapitulatif n'est plus valable.");
        }
        drafts.remove(chatId, draft);
        return new Answer("Demande abandonnée. Rien n'a été enregistré.");
    }

    private Answer start(long chatId, String text) {
        CreditGateway.Reply linked = credits.list(chatId);
        if (!linked.success()) {
            return new Answer(linked.message());
        }
        return update(chatId, new Draft(null, null, null, null), text);
    }

    private Answer update(long chatId, Draft draft, String text) {
        Integer months = draft.months();
        BigDecimal amount = draft.amount();
        Matcher duration = DURATION.matcher(text);
        if (duration.find()) {
            int value = Integer.parseInt(duration.group(1));
            months = duration.group(2).equals("mois") ? value : value * 12;
            text = duration.replaceFirst(" ");
        }
        BigDecimal number = number(text);
        boolean hasUnit = text.matches(".*\\d\\s*(k\\b|mille\\b)?\\s*(dh|mad|dirhams?)\\b.*");
        if (number != null) {
            if (amount != null && months == null && !hasUnit) {
                if (number.stripTrailingZeros().scale() <= 0 && number.compareTo(BigDecimal.valueOf(999)) <= 0) {
                    months = number.intValue();
                }
            } else {
                amount = number;
            }
        }
        Draft next = new Draft(UUID.randomUUID().toString().substring(0, 8), amount, months, clock.instant().plus(DRAFT_VALIDITY));
        drafts.put(chatId, next);
        if (amount == null) {
            return new Answer("Quel montant souhaitez-vous emprunter, en DH ?");
        }
        if (months == null) {
            return new Answer("Sur quelle durée ? Par exemple : 24 mois");
        }
        return new Answer("Récapitulatif de votre demande\n\nMontant : " + amount.toPlainString() + " DH\nDurée : " + months
                + " mois\n\nConfirmez-vous cette demande ? Rien n'est envoyé avant votre confirmation.", next.id());
    }

    private Draft current(long chatId) {
        Draft draft = drafts.get(chatId);
        if (draft != null && draft.expiresAt().isBefore(clock.instant())) {
            drafts.remove(chatId, draft);
            return null;
        }
        return draft;
    }

    private static BigDecimal number(String text) {
        Matcher m = AMOUNT.matcher(text);
        if (!m.find()) {
            return null;
        }
        String digits = m.group(1).replaceAll("[ .,]", "");
        if (digits.length() > 12) {
            return null;
        }
        BigDecimal value = new BigDecimal(m.group(2) == null ? digits : digits + "." + m.group(2));
        return m.group(3) == null ? value : value.multiply(BigDecimal.valueOf(1000)).stripTrailingZeros();
    }

    private static String normalize(String message) {
        return Normalizer.normalize(message, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("[\\s\\u00A0\\u202F]+", " ").strip().toLowerCase(Locale.ROOT);
    }

    private static Optional<Answer> answer(String text) {
        return Optional.of(new Answer(text));
    }
}
