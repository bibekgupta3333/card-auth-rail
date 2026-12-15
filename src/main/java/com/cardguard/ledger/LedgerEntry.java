package com.cardguard.ledger;

import java.time.Instant;
import java.util.List;

public record LedgerEntry(String operationId, String authorizationId, String account, String currency,
                          long debitMinor, long creditMinor, Instant timestamp) {
    public static List<LedgerEntry> clearing(String operationId, String authorizationId, String currency,
                                             long amount, Instant timestamp) {
        return pair(operationId, authorizationId, "CARD_SPEND", "ACCOUNT_FUNDS", currency, amount, timestamp);
    }

    public static List<LedgerEntry> refund(String operationId, String authorizationId, String currency,
                                           long amount, Instant timestamp) {
        return pair(operationId, authorizationId, "ACCOUNT_FUNDS", "CARD_SPEND", currency, amount, timestamp);
    }

    private static List<LedgerEntry> pair(String operationId, String authorizationId, String debitAccount,
                                          String creditAccount, String currency, long amount, Instant timestamp) {
        return List.of(new LedgerEntry(operationId, authorizationId, debitAccount, currency, amount, 0, timestamp),
                new LedgerEntry(operationId, authorizationId, creditAccount, currency, 0, amount, timestamp));
    }
}
