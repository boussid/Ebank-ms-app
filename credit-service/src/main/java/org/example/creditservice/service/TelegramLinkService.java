package org.example.creditservice.service;

import org.example.creditservice.entities.TelegramLink;
import org.example.creditservice.entities.TelegramLinkCode;
import org.example.creditservice.repository.TelegramLinkCodeRepository;
import org.example.creditservice.repository.TelegramLinkRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

@Service
public class TelegramLinkService {
    // Sans 0/O ni 1/I, faciles à confondre
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;
    private static final Duration VALIDITY = Duration.ofMinutes(10);

    private final TelegramLinkRepository links;
    private final TelegramLinkCodeRepository codes;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public TelegramLinkService(TelegramLinkRepository links, TelegramLinkCodeRepository codes, Clock clock) {
        this.links = links;
        this.codes = codes;
        this.clock = clock;
    }

    /** Un nouveau code remplace le précédent. */
    @Transactional
    public TelegramLinkCode createCode(Long customerId) {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return codes.save(new TelegramLinkCode(customerId, code.toString(), clock.instant().plus(VALIDITY)));
    }

    @Transactional
    public void link(Long chatId, String rawCode) {
        String value = rawCode == null ? "" : rawCode.strip().toUpperCase(Locale.ROOT);
        TelegramLinkCode code = codes.findByCode(value)
                .filter(c -> c.getExpiresAt().isAfter(clock.instant()))
                .orElseThrow(() -> new IllegalArgumentException("Code invalide ou expiré. Créez-en un nouveau dans E-Bank, menu Telegram."));
        codes.delete(code);
        links.deleteById(chatId);
        links.findByCustomerId(code.getCustomerId()).ifPresent(links::delete);
        links.flush();
        links.save(new TelegramLink(chatId, code.getCustomerId(), clock.instant()));
    }

    public Optional<TelegramLink> findForCustomer(Long customerId) {
        return links.findByCustomerId(customerId);
    }

    @Transactional
    public void unlink(Long customerId) {
        links.findByCustomerId(customerId).ifPresent(links::delete);
    }

    public Long requireCustomerId(Long chatId) {
        return links.findById(chatId).map(TelegramLink::getCustomerId)
                .orElseThrow(() -> new IllegalStateException(
                        "Votre compte Telegram n'est pas associé à E-Bank. Connectez-vous au site, ouvrez le menu Telegram, créez un code puis envoyez ici : /lier CODE"));
    }
}
