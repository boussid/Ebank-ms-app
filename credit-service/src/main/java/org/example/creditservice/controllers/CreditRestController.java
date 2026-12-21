package org.example.creditservice.controllers;

import org.example.creditservice.dto.CreditDecision;
import org.example.creditservice.dto.CreditResponse;
import org.example.creditservice.dto.CreditStats;
import org.example.creditservice.dto.CreditSubmission;
import org.example.creditservice.entities.CreditChannel;
import org.example.creditservice.entities.CreditStatus;
import org.example.creditservice.service.CreditService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/credits")
public class CreditRestController {
    private final CreditService creditService;

    public CreditRestController(CreditService creditService) {
        this.creditService = creditService;
    }

    // Les droits par rôle sont définis dans SecurityConfig

    // ----- Client -----

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreditResponse submit(@AuthenticationPrincipal Jwt jwt, @RequestBody CreditSubmission submission) {
        return CreditResponse.from(creditService.submit(customerId(jwt), submission, CreditChannel.ANGULAR));
    }

    @GetMapping("/mine")
    public List<CreditResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return creditService.findForCustomer(customerId(jwt)).stream().map(CreditResponse::from).toList();
    }

    @GetMapping("/mine/{reference}")
    public CreditResponse mine(@AuthenticationPrincipal Jwt jwt, @PathVariable String reference) {
        return CreditResponse.from(creditService.findForCustomer(customerId(jwt), reference));
    }

    // ----- Conseiller -----

    @GetMapping
    public List<CreditResponse> all(@RequestParam(required = false) CreditStatus status) {
        return creditService.findAll(status).stream().map(CreditResponse::from).toList();
    }

    @PostMapping("/{reference}/decision")
    public CreditResponse decide(@PathVariable String reference, @RequestBody CreditDecision decision) {
        return CreditResponse.from(creditService.decide(reference, decision));
    }

    @GetMapping("/stats")
    public CreditStats stats(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return creditService.stats(from, to);
    }

    /** Identité vérifiée : elle vient du jeton signé par Keycloak, jamais de la requête. */
    private static Long customerId(Jwt jwt) {
        if (jwt.getClaim("customer_id") instanceof Number id) {
            return id.longValue();
        }
        throw new AccessDeniedException("Ce compte n'est rattaché à aucun client");
    }
}
