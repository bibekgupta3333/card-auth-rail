package com.cardguard.policy;

import java.util.Set;

import com.cardguard.common.DomainException;
import com.cardguard.common.Inputs;

public record SpendPolicy(long transactionLimitMinor, long dailyLimitMinor, long monthlyLimitMinor,
                          Set<String> blockedMccs, Set<String> blockedMerchants, Set<String> allowedCountries,
                          int velocityLimit, int fraudThreshold) {
    public SpendPolicy {
        Inputs.amount(transactionLimitMinor, "transactionLimitMinor");
        Inputs.amount(dailyLimitMinor, "dailyLimitMinor");
        Inputs.amount(monthlyLimitMinor, "monthlyLimitMinor");
        blockedMccs = Inputs.collection(blockedMccs);
        blockedMerchants = Inputs.collection(blockedMerchants);
        allowedCountries = Inputs.collection(allowedCountries);
        blockedMccs.forEach(Inputs::mcc);
        blockedMerchants.forEach(Inputs::merchantId);
        allowedCountries.forEach(Inputs::country);
        if (velocityLimit < 1 || velocityLimit > 100_000 || fraudThreshold < 1 || fraudThreshold > 101) {
            throw DomainException.invalid("Velocity limit must be 1–100000 and fraud threshold 1–101.");
        }
    }

    public static SpendPolicy defaults() {
        return new SpendPolicy(50_000, 60_000, 500_000, Set.of("7995"), Set.of(), Set.of("US"), 5, 70);
    }
}
