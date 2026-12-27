package org.example.ebankservice.service;

public class AccountNotFoundException extends RuntimeException {
    public AccountNotFoundException(String id) {
        super("Compte introuvable : " + id);
    }
}
