package org.example.creditservice.exceptions;

public class CreditNotFoundException extends RuntimeException {
    public CreditNotFoundException(String reference) {
        super("Demande introuvable : " + reference);
    }
}
