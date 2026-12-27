package org.example.gatewayservice;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Seules les adresses listées ici sont ouvertes. credit-service vérifie en plus le rôle et le propriétaire. */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(SecurityConfig::realmRoles);
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .cors(cors -> cors.configurationSource(corsSource()))
                .authorizeExchange(auth -> auth
                        .pathMatchers("/actuator/health").permitAll()
                        .pathMatchers("/CREDIT-SERVICE/credits/**", "/CREDIT-SERVICE/telegram/**").hasAnyRole("CLIENT", "CONSEILLER")
                        .pathMatchers(HttpMethod.GET, "/CUSTOMER-SERVICE/customers/**", "/EBANK-SERVICE/accounts/**", "/EBANK-SERVICE/simulation", "/EBANK-BOT/chat",
                                "/ANALYTICS-SERVICE/stats", "/ANALYTICS-SERVICE/stats/stream").hasRole("CONSEILLER")
                        .pathMatchers(HttpMethod.POST, "/EBANK-SERVICE/accounts/*/operations", "/EBANK-SERVICE/simulation/start",
                                "/EBANK-SERVICE/simulation/stop", "/STATEMENT-SERVICE/statements/generate").hasRole("CONSEILLER")
                        // Relevés : le service vérifie que le client ne lit que les siens
                        .pathMatchers(HttpMethod.GET, "/STATEMENT-SERVICE/statements", "/STATEMENT-SERVICE/statements/**").hasAnyRole("CLIENT", "CONSEILLER")
                        .anyExchange().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(new ReactiveJwtAuthenticationConverterAdapter(converter))))
                .build();
    }

    /** Autorise l'interface Angular, et elle seule, à appeler les API depuis un navigateur. */
    private static UrlBasedCorsConfigurationSource corsSource() {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of("http://localhost:4200"));
        cors.setAllowedMethods(List.of("GET", "POST", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        cors.setExposedHeaders(List.of("Content-Disposition"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    private static Collection<GrantedAuthority> realmRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream().<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
    }
}
