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
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/credits")
public class CreditRestController {
    // TODO Keycloak : PROVISOIRE, l'identité du client devra venir du jeton JWT et non d'un en-tête
    private static final String CUSTOMER_HEADER = "X-Customer-Id";

    private final CreditService creditService;

    public CreditRestController(CreditService creditService) {
        this.creditService = creditService;
    }

    // ----- Client -----

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreditResponse submit(@RequestHeader(CUSTOMER_HEADER) Long customerId, @RequestBody CreditSubmission submission) {
        return CreditResponse.from(creditService.submit(customerId, submission, CreditChannel.ANGULAR));
    }

    @GetMapping("/mine")
    public List<CreditResponse> mine(@RequestHeader(CUSTOMER_HEADER) Long customerId) {
        return creditService.findForCustomer(customerId).stream().map(CreditResponse::from).toList();
    }

    @GetMapping("/mine/{reference}")
    public CreditResponse mine(@RequestHeader(CUSTOMER_HEADER) Long customerId, @PathVariable String reference) {
        return CreditResponse.from(creditService.findForCustomer(customerId, reference));
    }

    // ----- Conseiller (TODO Keycloak : réserver au rôle CONSEILLER) -----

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
}
