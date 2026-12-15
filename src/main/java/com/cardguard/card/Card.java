package com.cardguard.card;

import com.cardguard.policy.SpendPolicy;

public record Card(String cardId, String accountId, Status status, SpendPolicy policy, long policyVersion) {
    public enum Status {
        ACTIVE, FROZEN, TERMINATED
    }

    public Card withStatus(Status status) {
        return new Card(cardId, accountId, status, policy, policyVersion);
    }

    public Card withPolicy(SpendPolicy policy) {
        return new Card(cardId, accountId, status, policy, Math.incrementExact(policyVersion));
    }
}
