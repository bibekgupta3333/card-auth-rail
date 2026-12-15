package com.cardguard.lifecycle;

import java.time.Instant;

public record LifecycleTransaction(String operationId, String authorizationId, Type type, long amountMinor,
                                   long postedBalanceMinor, long reservedAmountMinor, long availableBalanceMinor,
                                   Instant timestamp) {
    public enum Type {
        CLEARED, REVERSED, REFUNDED
    }
}
