package org.example.creditservice.controllers;

import org.example.creditservice.config.CurrentCustomer;
import org.example.creditservice.entities.TelegramLink;
import org.example.creditservice.entities.TelegramLinkCode;
import org.example.creditservice.service.TelegramLinkService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

/** Association du compte Telegram, uniquement depuis la session du client. */
@RestController
@RequestMapping("/telegram")
public class TelegramLinkController {
    private final TelegramLinkService service;

    public TelegramLinkController(TelegramLinkService service) {
        this.service = service;
    }

    public record LinkCode(String code, Instant expiresAt) {
    }

    public record LinkStatus(boolean linked, Instant linkedAt) {
    }

    @PostMapping("/link-code")
    public LinkCode createCode(@AuthenticationPrincipal Jwt jwt) {
        TelegramLinkCode code = service.createCode(CurrentCustomer.id(jwt));
        return new LinkCode(code.getCode(), code.getExpiresAt());
    }

    @GetMapping("/link")
    public LinkStatus status(@AuthenticationPrincipal Jwt jwt) {
        return service.findForCustomer(CurrentCustomer.id(jwt)).map(TelegramLink::getLinkedAt)
                .map(date -> new LinkStatus(true, date)).orElse(new LinkStatus(false, null));
    }

    @DeleteMapping("/link")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@AuthenticationPrincipal Jwt jwt) {
        service.unlink(CurrentCustomer.id(jwt));
    }
}
