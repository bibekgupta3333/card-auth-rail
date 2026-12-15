package com.cardguard.infrastructure.redis;

public final class RedisKeys {
    public static final String STATE = "cardguard:{ledger}:state";
    public static final String STREAM = "cardguard:{ledger}:events";
    public static final String RELAY_CURSOR = "cardguard:{ledger}:relay-cursor";

    private RedisKeys() {
    }
}
