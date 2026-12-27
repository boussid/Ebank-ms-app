package org.example.analyticsservice.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.KTable;
import org.example.analyticsservice.stream.DailyStats;
import org.example.analyticsservice.stream.OperationStatsTopology;
import org.example.analyticsservice.web.StatsBroadcaster;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafkaStreams;
import org.springframework.kafka.config.TopicBuilder;

import java.time.ZoneId;

@Configuration
@EnableKafkaStreams
public class StreamsConfig {

    /** Créé ici aussi, pour que le service démarre même si ebank-service n'a pas encore créé le topic. */
    @Bean
    NewTopic operationsTopic(@Value("${ebank.kafka.operations-topic}") String topic) {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    @Bean
    KTable<String, DailyStats> operationStats(StreamsBuilder builder, StatsBroadcaster broadcaster,
                                              @Value("${ebank.kafka.operations-topic}") String topic,
                                              @Value("${ebank.analytics.zone}") ZoneId zone) {
        return OperationStatsTopology.define(builder, topic, zone, broadcaster::changed);
    }
}
