package com.cardguard.authorization;

import static com.cardguard.authorization.ReasonCode.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import org.springframework.stereotype.Component;

@Component
public class DecisionEngine {
    private final List<AuthorizationRule> rules;

    public DecisionEngine() {
        rules = List.<AuthorizationRule>of(
                new PolicyRule(10, "Card status", context -> switch (context.card().status()) {
                    case ACTIVE -> null;
                    case FROZEN -> CARD_FROZEN;
                    case TERMINATED -> CARD_TERMINATED;
                }),
                new PolicyRule(20, "Account status", context -> decline(!context.accountActive(), ACCOUNT_SUSPENDED)),
                new PolicyRule(30, "Currency", context -> decline(
                        !context.command().currency().equals(context.accountCurrency()), CURRENCY_MISMATCH)),
                new PolicyRule(40, "Merchant category", context -> decline(context.card().policy().blockedMccs()
                        .contains(context.command().merchantCategoryCode()), MCC_BLOCKED)),
                new PolicyRule(50, "Merchant restriction", context -> decline(context.card().policy().blockedMerchants()
                        .contains(context.command().merchantId()), MERCHANT_BLOCKED)),
                new PolicyRule(60, "Country", context -> decline(!context.card().policy().allowedCountries().isEmpty()
                        && !context.card().policy().allowedCountries().contains(context.command().country()), COUNTRY_BLOCKED)),
                new PolicyRule(70, "Transaction limit", context -> decline(
                        context.command().amountMinor() > context.card().policy().transactionLimitMinor(), TRANSACTION_LIMIT)),
                new PolicyRule(80, "Daily limit", context -> decline(context.command().amountMinor()
                        > context.card().policy().dailyLimitMinor() - context.usedDailyMinor(), DAILY_LIMIT)),
                new PolicyRule(90, "Monthly budget", context -> decline(context.command().amountMinor()
                        > context.card().policy().monthlyLimitMinor() - context.usedMonthlyMinor(), BUDGET_EXCEEDED)),
                new PolicyRule(100, "Available funds", context -> decline(context.command().amountMinor()
                        > context.availableMinor(), INSUFFICIENT_FUNDS)),
                new PolicyRule(110, "Velocity", context -> decline(context.recentAttempts()
                        >= context.card().policy().velocityLimit(), VELOCITY_EXCEEDED)),
                new PolicyRule(120, "Fraud score", context -> decline(context.fraud().score()
                        >= context.card().policy().fraudThreshold(), FRAUD_SUSPECTED)))
                .stream().sorted(Comparator.comparingInt(AuthorizationRule::priority)).toList();
    }

    public List<RuleResult> evaluate(AuthorizationContext context) {
        List<RuleResult> trace = new ArrayList<>();
        for (AuthorizationRule rule : rules) {
            RuleResult result = rule.evaluate(context);
            trace.add(result);
            if (!result.passed()) {
                break;
            }
        }
        return List.copyOf(trace);
    }

    private static ReasonCode decline(boolean condition, ReasonCode code) {
        return condition ? code : null;
    }

    private record PolicyRule(int priority, String name, Function<AuthorizationContext, ReasonCode> check)
            implements AuthorizationRule {
        @Override
        public RuleResult evaluate(AuthorizationContext context) {
            return RuleResult.outcome(name, check.apply(context));
        }
    }
}
