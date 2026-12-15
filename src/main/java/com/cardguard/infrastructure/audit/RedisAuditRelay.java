package com.cardguard.infrastructure.audit;

import com.cardguard.account.AuditEvent;
import com.cardguard.infrastructure.redis.RedisKeys;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "cardguard.store", havingValue = "redis")
public class RedisAuditRelay {
    private static final Logger LOG = LoggerFactory.getLogger(RedisAuditRelay.class);
    private static final RedisScript<Long> ADVANCE =
            RedisScript.of(new ClassPathResource("redis/advance-relay.lua"), Long.class);
    private final StringRedisTemplate redis;
    private final KafkaTemplate<Object, Object> kafka;
    private final AuditCodec codec;
    private final String topic;
    private final Counter failures;

    public RedisAuditRelay(StringRedisTemplate redis, KafkaTemplate<Object, Object> kafka,
            AuditCodec codec, MeterRegistry registry,
            @Value("${cardguard.kafka.audit-topic:card.audit.events}") String topic) {
        this.redis = redis;
        this.kafka = kafka;
        this.codec = codec;
        this.topic = topic;
        failures = registry.counter("cardguard.audit.relay.failures");
    }

    @Scheduled(fixedDelayString = "${cardguard.audit.poll-ms:250}")
    public void poll() {
        try {
            publishBatch();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            failures.increment();
            LOG.warn("Audit relay will retry from its saved cursor: {}", exception.getClass().getSimpleName());
        }
    }

    @SuppressWarnings("unchecked")
    private void publishBatch() throws ExecutionException, InterruptedException, TimeoutException {
        String cursor = redis.opsForValue().get(RedisKeys.RELAY_CURSOR);
        if (cursor == null) {
            cursor = "0-0";
        }
        StreamOperations<String, String, String> stream = redis.opsForStream();
        List<MapRecord<String, String, String>> records = stream.read(StreamReadOptions.empty().count(32),
                StreamOffset.create(RedisKeys.STREAM, ReadOffset.from(cursor)));
        if (records == null) {
            return;
        }
        for (MapRecord<String, String, String> record : records) {
            for (AuditEvent event : codec.decodeEvents(record.getValue().get("events"))) {
                kafka.send(topic, event.accountId(), codec.encode(event)).get(5, TimeUnit.SECONDS);
            }
            String next = record.getId().getValue();
            Long advanced = redis.execute(ADVANCE, List.of(RedisKeys.RELAY_CURSOR), cursor, next);
            if (!Long.valueOf(1).equals(advanced)) {
                return;
            }
            cursor = next;
        }
    }
}
