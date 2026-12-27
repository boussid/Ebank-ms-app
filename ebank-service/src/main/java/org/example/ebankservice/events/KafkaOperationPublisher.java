package org.example.ebankservice.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

@Component
public class KafkaOperationPublisher {
    private static final Logger log = LoggerFactory.getLogger(KafkaOperationPublisher.class);
    private final KafkaTemplate<String, String> kafka;
    private final String topic;
    private final JsonMapper mapper = JsonMapper.shared();

    public KafkaOperationPublisher(KafkaTemplate<String, String> kafka, @Value("${ebank.kafka.operations-topic}") String topic) {
        this.kafka = kafka;
        this.topic = topic;
    }

    /** Appelé seulement après la validation en base : une opération annulée n'est jamais publiée. */
    @TransactionalEventListener
    public void publish(OperationRecorded event) {
        // La clé (le compte) garde les opérations d'un même compte dans l'ordre
        kafka.send(topic, event.accountId(), mapper.writeValueAsString(event)).whenComplete((result, error) -> {
            if (error != null) {
                log.error("Opération {} non publiée dans Kafka", event.operationId(), error);
            }
        });
    }
}
