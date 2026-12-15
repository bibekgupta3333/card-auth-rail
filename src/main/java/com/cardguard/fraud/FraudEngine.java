package com.cardguard.fraud;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

@Component
public class FraudEngine {
    private static final Set<String> HOME_COUNTRIES = Set.of("US");

    public FraudAssessment assess(String country, long amount, long transactionLimit, boolean newMerchant,
                                  long recentAttempts, long recentDeclines, String previousCountry) {
        List<FraudSignal> signals = new ArrayList<>();
        if (!HOME_COUNTRIES.contains(country)) {
            signals.add(new FraudSignal("UNUSUAL_COUNTRY", 25));
        }
        if (amount >= transactionLimit - transactionLimit / 5) {
            signals.add(new FraudSignal("LARGE_TRANSACTION", 20));
        }
        if (newMerchant) {
            signals.add(new FraudSignal("NEW_MERCHANT", 10));
        }
        if (recentAttempts >= 3) {
            signals.add(new FraudSignal("HIGH_VELOCITY", 30));
        }
        if (recentDeclines >= 2) {
            signals.add(new FraudSignal("REPEATED_DECLINES", 25));
        }
        if (previousCountry != null && !previousCountry.equals(country)) {
            signals.add(new FraudSignal("RAPID_COUNTRY_CHANGE", 40));
        }
        int score = Math.min(100, signals.stream().mapToInt(FraudSignal::score).sum());
        return new FraudAssessment(score, List.copyOf(signals));
    }

    public record FraudAssessment(int score, List<FraudSignal> signals) {
    }

    public record FraudSignal(String signal, int score) {
    }
}
