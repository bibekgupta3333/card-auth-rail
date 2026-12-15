package com.cardguard.account;

import java.time.Instant;
import java.util.Map;

public record AuditEvent(String eventId, String accountId, String eventType, String referenceId,
                         Instant timestamp, long aggregateVersion, Map<String, Object> details) {
    public AuditEvent {
        details = Map.copyOf(details);
    }
}
