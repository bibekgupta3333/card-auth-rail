package com.cardguard.infrastructure.redis;

import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

public record RedisStoreIdentity(String value) {
    public static final String FIELD = "identity";
    private static final RedisScript<Long> INITIALIZE =
            RedisScript.of(new ClassPathResource("redis/bootstrap-ledger.lua"), Long.class);

    public boolean initializeEmptyLedger(StringRedisTemplate redis) {
        Long initialized = redis.execute(INITIALIZE,
                List.of(RedisKeys.STATE, RedisKeys.STREAM, RedisKeys.RELAY_CURSOR), value);
        return Long.valueOf(1).equals(initialized);
    }
}
