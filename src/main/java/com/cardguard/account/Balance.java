package com.cardguard.account;

public record Balance(String accountId, String currency, long postedBalanceMinor,
                      long reservedAmountMinor, long availableBalanceMinor) {
}
