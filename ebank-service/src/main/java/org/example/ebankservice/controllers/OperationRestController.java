package org.example.ebankservice.controllers;

import org.example.ebankservice.dto.AccountMonth;
import org.example.ebankservice.dto.NewOperation;
import org.example.ebankservice.entities.Operation;
import org.example.ebankservice.service.OperationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

@RestController
public class OperationRestController {
    private final OperationService operations;

    public OperationRestController(OperationService operations) {
        this.operations = operations;
    }

    @GetMapping("/accounts/{id}/operations")
    public List<Operation> history(@PathVariable String id) {
        return operations.history(id);
    }

    @PostMapping("/accounts/{id}/operations")
    @ResponseStatus(HttpStatus.CREATED)
    public Operation record(@PathVariable String id, @RequestBody NewOperation request) {
        return operations.record(id, request);
    }

    /** Lecture des opérations d'un mois par le service des relevés (rôle BATCH). */
    @GetMapping("/statement-data")
    public List<AccountMonth> month(@RequestParam YearMonth month,
                                    @RequestParam(defaultValue = "Africa/Casablanca") ZoneId zone) {
        return operations.month(month, zone);
    }
}
