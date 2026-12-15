package com.cardguard.infrastructure;

import com.cardguard.account.AccountService;
import com.cardguard.account.AccountService.CreateAccount;
import com.cardguard.authorization.AuthorizationCommand;
import com.cardguard.authorization.AuthorizationDecision;
import com.cardguard.authorization.AuthorizationService;
import com.cardguard.authorization.DecisionEngine;
import com.cardguard.card.CardService;
import com.cardguard.card.CardService.CreateCard;
import com.cardguard.fraud.FraudEngine;
import com.cardguard.common.DomainException;
import com.cardguard.infrastructure.audit.AuditCodec;
import com.cardguard.infrastructure.redis.RedisAccountStore;
import com.cardguard.infrastructure.redis.RedisKeys;
import com.cardguard.infrastructure.redis.RedisStoreIdentity;
import com.cardguard.lifecycle.LifecycleCommand;
import com.cardguard.lifecycle.LifecycleService;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers(disabledWithoutDocker = true)
class RedisAccountStoreTest {
    @Container
    private static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7.4.5-alpine").withExposedPorts(6379);

    @Test
    void serializesConcurrentWritersAndReplaysAfterAStoreRestart() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-14T15:00:00Z"), ZoneOffset.UTC);
        var configuration = new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379));
        var connections = new LettuceConnectionFactory(configuration);
        connections.afterPropertiesSet();
        var meters = new SimpleMeterRegistry();
        try {
            var redis = new StringRedisTemplate(connections);
            var codec = new AuditCodec(JsonMapper.builder().findAndAddModules().build());
            var identity = new RedisStoreIdentity("test-ledger");
            assertThat(identity.initializeEmptyLedger(redis)).isTrue();
            var store = new RedisAccountStore(redis, codec, identity);
            var accounts = new AccountService(store, clock);
            accounts.create(new CreateAccount("SYN-ACCOUNT-REDIS", "USD", 10_000));
            new CardService(store, clock).create(new CreateCard("SYN-CARD-REDIS", "SYN-ACCOUNT-REDIS"));
            var service = new AuthorizationService(store, clock, new DecisionEngine(), new FraudEngine(), meters);
            var start = new CountDownLatch(1);
            var one = request("auth_redis_one");
            var two = request("auth_redis_two");
            AuthorizationDecision first;
            AuthorizationDecision second;
            try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
                var requestOne = workers.submit(() -> {
                    start.await();
                    return service.authorize(one);
                });
                var requestTwo = workers.submit(() -> {
                    start.await();
                    return service.authorize(two);
                });
                start.countDown();
                first = requestOne.get(10, TimeUnit.SECONDS);
                second = requestTwo.get(10, TimeUnit.SECONDS);
            }
            assertThat(List.of(first.decision(), second.decision())).containsExactlyInAnyOrder(
                    AuthorizationDecision.Decision.APPROVED, AuthorizationDecision.Decision.DECLINED);
            assertThat(accounts.balance("SYN-ACCOUNT-REDIS").availableBalanceMinor()).isEqualTo(2_000);

            var restarted = new RedisAccountStore(redis, codec, identity);
            var reloaded = new AuthorizationService(restarted, clock, new DecisionEngine(), new FraudEngine(), meters);
            assertThat(reloaded.authorize(one)).isEqualTo(first);
            assertThat(reloaded.authorize(two)).isEqualTo(second);
            var lifecycle = new LifecycleService(restarted, clock);
            String approval = first.decision() == AuthorizationDecision.Decision.APPROVED
                    ? first.authorizationId() : second.authorizationId();
            var clear = new LifecycleCommand("operation_redis_clear", null);
            assertThat(lifecycle.clear(approval, clear)).isEqualTo(lifecycle.clear(approval, clear));
            assertThat(accounts.balance("SYN-ACCOUNT-REDIS").postedBalanceMinor()).isEqualTo(2_000);
            assertThat(accounts.ledger("SYN-ACCOUNT-REDIS")).hasSize(2);
            assertThat(redis.opsForStream().size(RedisKeys.STREAM)).isEqualTo(6L);

            accounts.create(new CreateAccount("SYN-ACCOUNT-OTHER", "USD", 10_000));
            new CardService(store, clock).create(new CreateCard("SYN-CARD-OTHER", "SYN-ACCOUNT-OTHER"));
            var conflict = request(approval, "SYN-CARD-OTHER");
            assertThat(assertThrows(DomainException.class, () -> service.authorize(conflict)).code())
                    .isEqualTo("ID_CONFLICT");
            assertThat(accounts.balance("SYN-ACCOUNT-OTHER").availableBalanceMinor()).isEqualTo(10_000);

            // Count the two hash reads on the isolated Redis instance, excluding fixture setup.
            assertThat(REDIS.execInContainer("redis-cli", "CONFIG", "RESETSTAT").getStdout().trim()).isEqualTo("OK");
            assertThat(service.authorize(request("auth_other", "SYN-CARD-OTHER")).availableBalanceMinor())
                    .isEqualTo(2_000);
            assertThat(REDIS.execInContainer("redis-cli", "INFO", "commandstats").getStdout())
                    .contains("cmdstat_hmget:calls=2,");

            redis.opsForHash().delete(RedisKeys.STATE, "account:SYN-ACCOUNT-REDIS");
            assertThat(assertThrows(DomainException.class,
                    () -> accounts.create(new CreateAccount("SYN-ACCOUNT-REDIS", "USD", 10_000))).kind())
                    .isEqualTo(DomainException.Kind.UNAVAILABLE);

            redis.delete(RedisKeys.STATE);
            assertThat(assertThrows(DomainException.class, () -> reloaded.authorize(one)).kind())
                    .isEqualTo(DomainException.Kind.UNAVAILABLE);
            assertThat(assertThrows(DomainException.class,
                    () -> accounts.create(new CreateAccount("SYN-ACCOUNT-REDIS", "USD", 10_000))).kind())
                    .isEqualTo(DomainException.Kind.UNAVAILABLE);
        } finally {
            meters.close();
            connections.destroy();
        }
    }

    private static AuthorizationCommand request(String id) {
        return request(id, "SYN-CARD-REDIS");
    }

    private static AuthorizationCommand request(String id, String cardId) {
        return new AuthorizationCommand(id, cardId, "merchant_test", "5734", 8_000, "USD", "US", null);
    }
}
