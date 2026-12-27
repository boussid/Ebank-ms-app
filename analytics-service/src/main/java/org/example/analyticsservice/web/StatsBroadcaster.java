package org.example.analyticsservice.web;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Prévient les tableaux de bord ouverts qu'un compte vient de changer (Server-Sent Events). */
@Component
public class StatsBroadcaster {
    private static final long TIMEOUT = Duration.ofMinutes(30).toMillis();
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(TIMEOUT);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        send(emitter, SseEmitter.event().name("ready").data("ok"));
        return emitter;
    }

    public void changed(String accountId) {
        emitters.forEach(e -> send(e, SseEmitter.event().name("update").data(accountId)));
    }

    /** Garde la connexion ouverte à travers la passerelle. */
    @Scheduled(fixedDelay = 25_000)
    void heartbeat() {
        emitters.forEach(e -> send(e, SseEmitter.event().comment("ping")));
    }

    int subscribers() {
        return emitters.size();
    }

    private void send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException e) {
            emitters.remove(emitter);
        }
    }
}
