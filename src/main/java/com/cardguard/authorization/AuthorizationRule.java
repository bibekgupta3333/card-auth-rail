package com.cardguard.authorization;

public interface AuthorizationRule {
    RuleResult evaluate(AuthorizationContext context);

    int priority();
}
