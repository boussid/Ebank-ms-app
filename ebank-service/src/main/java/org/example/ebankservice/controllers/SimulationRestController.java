package org.example.ebankservice.controllers;

import org.example.ebankservice.service.OperationSimulator;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Démarre ou arrête la simulation d'opérations (réservé au conseiller). */
@RestController
public class SimulationRestController {
    private final OperationSimulator simulator;

    public SimulationRestController(OperationSimulator simulator) {
        this.simulator = simulator;
    }

    @GetMapping("/simulation")
    public OperationSimulator.Status status() {
        return simulator.status();
    }

    @PostMapping("/simulation/start")
    public OperationSimulator.Status start() {
        return simulator.start();
    }

    @PostMapping("/simulation/stop")
    public OperationSimulator.Status stop() {
        return simulator.stop();
    }
}
