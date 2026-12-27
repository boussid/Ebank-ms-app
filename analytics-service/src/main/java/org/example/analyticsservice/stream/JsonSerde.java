package org.example.analyticsservice.stream;

import org.apache.kafka.common.serialization.Serde;
import org.apache.kafka.common.serialization.Serdes;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

final class JsonSerde {
    private static final JsonMapper MAPPER = JsonMapper.shared();

    private JsonSerde() {
    }

    static <T> Serde<T> of(Class<T> type) {
        return Serdes.serdeFrom(
                (topic, value) -> value == null ? null : MAPPER.writeValueAsBytes(value),
                (topic, bytes) -> bytes == null ? null : MAPPER.readValue(new String(bytes, StandardCharsets.UTF_8), type));
    }

    static OperationEvent parse(String json) {
        try {
            return MAPPER.readValue(json, OperationEvent.class);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
