package com.cardguard.infrastructure.audit;

import com.cardguard.account.AuditEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "cardguard.store", havingValue = "redis")
public class PostgresAuditProjection {
    private static final String INSERT = """
            INSERT INTO audit_events (event_id, account_id, event_type, aggregate_version, recorded_at, payload)
            VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb))
            ON CONFLICT (event_id) DO NOTHING
            """;
    private static final String MATCH = "SELECT payload = CAST(? AS jsonb) FROM audit_events WHERE event_id = ?";
    private final AuditCodec codec;
    private final PostgresConnections connections;
    private final String schema;
    private boolean initialized;

    public PostgresAuditProjection(AuditCodec codec, PostgresConnections connections) throws IOException {
        this.codec = codec;
        this.connections = connections;
        try (var input = new ClassPathResource("db/audit.sql").getInputStream()) {
            this.schema = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @KafkaListener(topics = "${cardguard.kafka.audit-topic:card.audit.events}",
            groupId = "cardguard-audit-projection", batch = "true",
            properties = {"auto.offset.reset=earliest", "enable.auto.commit=false",
                    "key.deserializer=org.apache.kafka.common.serialization.StringDeserializer",
                    "value.deserializer=org.apache.kafka.common.serialization.StringDeserializer"})
    public void project(List<String> payloads) throws SQLException {
        List<AuditEvent> events = payloads.stream().map(payload -> codec.decode(payload, AuditEvent.class)).toList();
        try (Connection connection = connections.open()) {
            ensureSchema(connection);
            connection.setAutoCommit(false);
            try {
                writeBatch(connection, events, payloads);
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    private static void writeBatch(Connection connection, List<AuditEvent> events, List<String> payloads)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT)) {
            for (int index = 0; index < events.size(); index++) {
                AuditEvent event = events.get(index);
                statement.setString(1, event.eventId());
                statement.setString(2, event.accountId());
                statement.setString(3, event.eventType());
                statement.setLong(4, event.aggregateVersion());
                statement.setObject(5, OffsetDateTime.ofInstant(event.timestamp(), ZoneOffset.UTC));
                statement.setString(6, payloads.get(index));
                statement.addBatch();
            }
            int[] updates = statement.executeBatch();
            for (int index = 0; index < updates.length; index++) {
                if (updates[index] != 1) {
                    verifyReplay(connection, events.get(index).eventId(), payloads.get(index));
                }
            }
        }
    }

    private static void verifyReplay(Connection connection, String eventId, String payload) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(MATCH)) {
            statement.setString(1, payload);
            statement.setString(2, eventId);
            try (var result = statement.executeQuery()) {
                if (!result.next() || !result.getBoolean(1)) {
                    throw new SQLException("Audit history conflicts with a replayed event.");
                }
            }
        }
    }

    private synchronized void ensureSchema(Connection connection) throws SQLException {
        if (!initialized) {
            try (Statement statement = connection.createStatement()) {
                statement.execute(schema);
            }
            initialized = true;
        }
    }
}
