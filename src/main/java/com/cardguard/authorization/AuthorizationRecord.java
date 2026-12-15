package com.cardguard.authorization;

import java.time.Instant;

public record AuthorizationRecord(AuthorizationCommand command, AuthorizationDecision decision,
                                  Instant receivedAt, Status status, long refundedAmountMinor) {
    public enum Status {
        HELD, CLEARED, REVERSED, DECLINED
    }

    public AuthorizationRecord transitionTo(Status status) {
        return new AuthorizationRecord(command, decision, receivedAt, status, refundedAmountMinor);
    }

    public AuthorizationRecord refund(long amountMinor) {
        return new AuthorizationRecord(command, decision, receivedAt, status,
                Math.addExact(refundedAmountMinor, amountMinor));
    }
}
