package com.cardguard.account;

import java.util.function.Function;

public interface AccountStore {
    void create(Account account);

    // Commit account changes only if the callback succeeds.
    <T> T transact(String accountId, Function<Account, T> action);

    // A null expected account opens an existing ID. A non-null one reserves it on successful first use.
    <T> T transactAuthorization(String authorizationId, String expectedAccountId, Function<Account, T> action);

    // Resolve the card owner and transact a globally indexed authorization on that account.
    default <T> T transactAuthorizationForCard(String authorizationId, String cardId, Function<Account, T> action) {
        String accountId = transactCard(cardId, null, Account::id);
        return transactAuthorization(authorizationId, accountId, action);
    }

    <T> T transactCard(String cardId, String expectedAccountId, Function<Account, T> action);
}
