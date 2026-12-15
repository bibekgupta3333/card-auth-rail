package com.cardguard.infrastructure.audit;

import com.cardguard.account.AuditEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AuditCodec {
    private static final TypeReference<List<AuditEvent>> EVENT_LIST = new TypeReference<>() { };
    private final ObjectMapper mapper;

    public AuditCodec(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String encode(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not encode CardGuard state", exception);
        }
    }

    public <T> T decode(String value, Class<T> type) {
        try {
            return mapper.readValue(value, type);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not decode CardGuard state", exception);
        }
    }

    public List<AuditEvent> decodeEvents(String value) {
        try {
            return mapper.readValue(value, EVENT_LIST);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not decode CardGuard audit records", exception);
        }
    }
}
