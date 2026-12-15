package com.cardguard.authorization;

import java.time.Instant;

import com.cardguard.common.Inputs;

public record AuthorizationCommand(String authorizationId, String cardId, String merchantId,
                                   String merchantCategoryCode, long amountMinor, String currency,
                                   String country, Instant timestamp) {
    public AuthorizationCommand {
        Inputs.externalId(authorizationId, "authorizationId");
        Inputs.syntheticId(cardId, "cardId");
        Inputs.merchantId(merchantId);
        Inputs.mcc(merchantCategoryCode);
        Inputs.amount(amountMinor, "amountMinor");
        Inputs.currency(currency);
        Inputs.country(country);
    }
}
