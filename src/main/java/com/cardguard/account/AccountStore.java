package com.cardguard.account;

import java.util.function.Function;

public interface AccountStore {
    void create(Account account);

    // Commit account changes only if the callback succeeds.
    <T> T transact(String accountId, Function<Account, T> action);

    // A null expected account opens an existing ID. A non-null one reserves it on successful first use.
    <T> T transactAuthorization(String authorizationId, String expectedAccountId, Function<Account, T> action);

    <T> T transactCard(String cardId, String expectedAccountId, Function<Account, T> action);
}
