package com.cardguard.infrastructure.redis;

import com.cardguard.infrastructure.audit.PostgresConnections;
import java.sql.SQLException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "cardguard.store", havingValue = "redis")
public class RedisBootstrapConfiguration {
    @Bean
    RedisStoreIdentity redisStoreIdentity(PostgresConnections postgres, StringRedisTemplate redis) throws SQLException {
        String candidate = UUID.randomUUID().toString();
        try (var connection = postgres.open()) {
            connection.setAutoCommit(false);
            try (var statement = connection.createStatement()) {
                statement.execute("SELECT pg_advisory_xact_lock(31804963)");
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS cardguard_store_identity (
                            namespace text PRIMARY KEY,
                            identity_value text NOT NULL
                        )
                        """);
            }
            boolean fresh;
            try (var statement = connection.prepareStatement("""
                    INSERT INTO cardguard_store_identity (namespace, identity_value)
                    VALUES ('ledger', ?) ON CONFLICT (namespace) DO NOTHING
                    """)) {
                statement.setString(1, candidate);
                fresh = statement.executeUpdate() == 1;
            }

            RedisStoreIdentity identity;
            if (fresh) {
                identity = new RedisStoreIdentity(candidate);
                if (!identity.initializeEmptyLedger(redis)) {
                    throw reconciliationRequired();
                }
            } else {
                try (var statement = connection.prepareStatement("""
                        SELECT identity_value FROM cardguard_store_identity WHERE namespace = 'ledger'
                        """);
                        var result = statement.executeQuery()) {
                    if (!result.next()) {
                        throw reconciliationRequired();
                    }
                    identity = new RedisStoreIdentity(result.getString(1));
                }
                Object redisIdentity = redis.opsForHash().get(RedisKeys.STATE, RedisStoreIdentity.FIELD);
                if (!identity.value().equals(redisIdentity) || !Boolean.TRUE.equals(redis.hasKey(RedisKeys.STREAM))) {
                    throw reconciliationRequired();
                }
            }
            connection.commit();
            return identity;
        }
    }

    private static IllegalStateException reconciliationRequired() {
        return new IllegalStateException("CardGuard store identity is inconsistent. Reconcile Redis and PostgreSQL before startup.");
    }
}
