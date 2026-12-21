package org.example.creditservice.config;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

public final class CurrentCustomer {
    private CurrentCustomer() {
    }

    /** Identité vérifiée : elle vient du jeton signé par Keycloak, jamais de la requête. */
    public static Long id(Jwt jwt) {
        if (jwt.getClaim("customer_id") instanceof Number id) {
            return id.longValue();
        }
        throw new AccessDeniedException("Ce compte n'est rattaché à aucun client");
    }
}
