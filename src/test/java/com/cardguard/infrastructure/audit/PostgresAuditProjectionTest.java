package com.cardguard.infrastructure.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.cardguard.account.AuditEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class PostgresAuditProjectionTest {
    @Container
    private static final GenericContainer<?> POSTGRES = new GenericContainer<>("postgres:17.6-alpine")
            .withEnv("POSTGRES_DB", "cardguard")
            .withEnv("POSTGRES_USER", "cardguard")
            .withEnv("POSTGRES_PASSWORD", "test-only")
            .withExposedPorts(5432)
            .waitingFor(Wait.forListeningPort());

    @Test
    void projectsBatchesAndRollsBackNewRowsOnConflictingReplay() throws Exception {
        String url = "jdbc:postgresql://%s:%d/cardguard".formatted(POSTGRES.getHost(), POSTGRES.getMappedPort(5432));
        var connections = new PostgresConnections(url, "cardguard", "test-only");
        try {
            var codec = new AuditCodec(new ObjectMapper().findAndRegisterModules());
            var projection = new PostgresAuditProjection(codec, connections);
            String first = codec.encode(event(1, "auth_one"));
            String second = codec.encode(event(2, "auth_two"));
            String conflicting = codec.encode(event(1, "auth_conflict"));

            projection.project(List.of(first, first));
            assertThat(count(connections)).isEqualTo(1);
            assertThrows(SQLException.class, () -> projection.project(List.of(second, conflicting)));
            assertThat(count(connections)).isEqualTo(1);
            projection.project(List.of(first, second));
            assertThat(count(connections)).isEqualTo(2);
        } finally {
            connections.close();
        }
    }

    private static AuditEvent event(long version, String authorizationId) {
        return new AuditEvent("event_" + version, "SYN-ACCOUNT-001", "AUTHORIZATION_APPROVED", authorizationId,
                Instant.parse("2026-01-01T00:00:00Z"), version, Map.of("amountMinor", 100));
    }

    private static int count(PostgresConnections connections) throws SQLException {
        try (var connection = connections.open();
                var statement = connection.createStatement();
                var result = statement.executeQuery("SELECT COUNT(*) FROM audit_events")) {
            result.next();
            return result.getInt(1);
        }
    }
}
