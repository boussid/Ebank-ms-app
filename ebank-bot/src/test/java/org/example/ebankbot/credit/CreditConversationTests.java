package org.example.ebankbot.credit;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CreditConversationTests {
    private final List<String> submitted = new ArrayList<>();
    private boolean linked = true;
    private final CreditGateway gateway = new CreditGateway() {
        public Reply link(long chatId, String code) {
            return new Reply(true, "associé " + code);
        }

        public Reply submit(long chatId, BigDecimal amount, int months) {
            submitted.add(chatId + ":" + amount.toPlainString() + ":" + months);
            return new Reply(true, "CR-1");
        }

        public Reply list(long chatId) {
            return new Reply(linked, linked ? "liste" : "non associé");
        }
    };
    private final CreditConversation conversation = new CreditConversation(gateway);

    private CreditConversation.Answer say(String text) {
        return conversation.onMessage(1, text).orElseThrow();
    }

    @Test
    void rienNEstCreeAvantLaConfirmation() {
        assertNull(say("/credit").confirmationId());
        assertNull(say("80 000").confirmationId());
        String id = say("48").confirmationId();
        assertNotNull(id);
        assertTrue(submitted.isEmpty());
        assertEquals("CR-1", conversation.confirm(1, id).text());
        conversation.confirm(1, id);
        assertEquals(List.of("1:80000:48"), submitted, "un double clic ne crée qu'une demande");
    }

    @Test
    void uneAnnulationOuUnAbandonNeCreeRien() {
        String id = say("Je veux un crédit de 80000 DH sur 4 ans").confirmationId();
        conversation.cancel(1, id);
        conversation.confirm(1, id);
        say("/credit 5000 dh 12 mois");
        say("/annuler");
        assertTrue(submitted.isEmpty());
    }

    @Test
    void seulLeDernierRecapitulatifPeutEtreConfirme() {
        String old = say("/credit 20000 DH 24 mois").confirmationId();
        String current = say("plutôt 30 000 DH").confirmationId();
        conversation.confirm(1, old);
        conversation.confirm(2, current);
        assertTrue(submitted.isEmpty());
        assertEquals("CR-1", say("Je confirme").text());
        assertEquals(List.of("1:30000:24"), submitted);
    }

    @Test
    void unRefusEcritNeConfirmePas() {
        say("/credit 20000 DH 24 mois");
        say("je ne confirme pas");
        say("non");
        assertTrue(submitted.isEmpty());
    }

    @Test
    void unRecapitulatifExpireNeCreeRien() {
        var clock = new Object() {
            Duration offset = Duration.ZERO;
        };
        CreditConversation timed = new CreditConversation(gateway, new Clock() {
            public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            public Clock withZone(java.time.ZoneId zone) { return this; }
            public java.time.Instant instant() { return java.time.Instant.EPOCH.plus(clock.offset); }
        });
        String id = timed.onMessage(1, "/credit 20000 DH 24 mois").orElseThrow().confirmationId();
        clock.offset = Duration.ofMinutes(16);
        timed.confirm(1, id);
        assertTrue(submitted.isEmpty());
    }

    @Test
    void unCompteNonAssocieNePeutPasCommencer() {
        linked = false;
        assertEquals("non associé", say("/credit 20000 DH 24 mois").text());
        assertTrue(conversation.onMessage(1, "je confirme").isEmpty());
        assertTrue(submitted.isEmpty());
    }

    @Test
    void lesMontantsSontBienLus() {
        assertTrue(say("/credit 80k sur 48 mois").text().contains("80000 DH"));
        assertTrue(say("/credit 1.500,50 dh 12 mois").text().contains("1500.50 DH"));
        assertTrue(say("/credit 12 mois 45000").text().contains("45000 DH"));
        assertTrue(conversation.onMessage(9, "C'est quoi un taux d'intérêt ?").isEmpty());
    }
}
