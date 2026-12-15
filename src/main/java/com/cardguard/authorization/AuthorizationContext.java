package com.cardguard.authorization;

import com.cardguard.card.Card;
import com.cardguard.fraud.FraudEngine.FraudAssessment;

public record AuthorizationContext(AuthorizationCommand command, Card card, boolean accountActive,
                                   String accountCurrency, long availableMinor, long usedDailyMinor,
                                   long usedMonthlyMinor, long recentAttempts, FraudAssessment fraud) {
}
