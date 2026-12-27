package org.example.statementservice.source;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Map;

/** Jeton OAuth 2.0 du compte de service (client credentials), renouvelé avant expiration. */
@Component
public class ServiceTokenProvider {
    private final RestClient http = RestClient.create();
    private final String tokenUrl;
    private final String clientId;
    private final String clientSecret;
    private String token;
    private Instant renewAt = Instant.EPOCH;

    public ServiceTokenProvider(@Value("${ebank.keycloak.token-url}") String tokenUrl,
                                @Value("${ebank.keycloak.client-id}") String clientId,
                                @Value("${ebank.keycloak.client-secret}") String clientSecret) {
        this.tokenUrl = tokenUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public synchronized String token() {
        if (Instant.now().isBefore(renewAt)) {
            return token;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        Map<?, ?> response = http.post().uri(tokenUrl).body(form).retrieve().body(Map.class);
        if (response == null || !(response.get("access_token") instanceof String value)) {
            throw new IllegalStateException("Keycloak n'a pas renvoyé de jeton");
        }
        long seconds = response.get("expires_in") instanceof Number n ? n.longValue() : 60;
        token = value;
        renewAt = Instant.now().plusSeconds(Math.max(0, seconds - 30));
        return token;
    }
}
