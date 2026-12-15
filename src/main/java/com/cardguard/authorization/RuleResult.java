package com.cardguard.authorization;

public record RuleResult(String rule, boolean passed, ReasonCode reasonCode) {
    public static RuleResult outcome(String rule, ReasonCode decline) {
        return new RuleResult(rule, decline == null, decline == null ? ReasonCode.APPROVED : decline);
    }
}
