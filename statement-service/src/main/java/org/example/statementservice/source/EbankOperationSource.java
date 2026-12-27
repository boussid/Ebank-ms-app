package org.example.statementservice.source;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Lecture des opérations dans ebank-service, trouvé par Eureka, avec le jeton du compte de service.
 * On choisit l'instance avec LoadBalancerClient au lieu de déclarer un RestClient.Builder
 * « @LoadBalanced » : le client Eureka réutiliserait ce builder pour joindre Eureka lui-même
 * et ne pourrait plus s'inscrire.
 */
@Configuration
public class EbankOperationSource {

    @Bean
    OperationSource operationSource(LoadBalancerClient loadBalancer, ServiceTokenProvider tokens,
                                    @Value("${ebank.statements.source-service}") String serviceId,
                                    @Value("${ebank.statements.zone}") String zone) {
        RestClient client = RestClient.create();
        return month -> {
            ServiceInstance instance = loadBalancer.choose(serviceId);
            if (instance == null) {
                throw new IllegalStateException(serviceId + " n'est pas inscrit dans Eureka");
            }
            List<AccountMonth> result = client.get()
                    .uri(instance.getUri() + "/statement-data?month={month}&zone={zone}", month, zone)
                    .header("Authorization", "Bearer " + tokens.token())
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<AccountMonth>>() {
                    });
            return result == null ? List.of() : result;
        };
    }
}
