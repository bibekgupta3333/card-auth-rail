package com.cardguard.authorization;

import java.util.List;

import com.cardguard.fraud.FraudEngine.FraudSignal;

public record AuthorizationDecision(String authorizationId, Decision decision, ReasonCode reasonCode,
                                    long reservedAmountMinor, long availableBalanceMinor, long processingTimeMs,
                                    int fraudScore, List<RuleResult> rules, List<FraudSignal> fraudSignals) {
    public AuthorizationDecision {
        rules = List.copyOf(rules);
        fraudSignals = List.copyOf(fraudSignals);
    }

    public enum Decision {
        APPROVED, DECLINED
    }
}
