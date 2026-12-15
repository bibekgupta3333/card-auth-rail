package com.cardguard.account;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import com.cardguard.common.DomainException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(name = "cardguard.store", havingValue = "memory", matchIfMissing = true)
public class InMemoryAccountStore implements AccountStore {
    private final ConcurrentMap<String, AccountSlot> accounts = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, String> authorizationOwners = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, String> cardOwners = new ConcurrentHashMap<>();

    @Override
    public void create(Account account) {
        if (accounts.putIfAbsent(account.id(), new AccountSlot(account.copy())) != null) {
            throw DomainException.conflict("ALREADY_EXISTS", "Account already exists.");
        }
    }

    @Override
    public <T> T transact(String accountId, Function<Account, T> action) {
        AccountSlot slot = accounts.get(accountId);
        if (slot == null) {
            throw DomainException.missing("Account");
        }
        return slot.apply(action);
    }

    @Override
    public <T> T transactAuthorization(String authorizationId, String expectedAccountId, Function<Account, T> action) {
        return transactIndexed(authorizationOwners, authorizationId, expectedAccountId, "Authorization", action);
    }

    @Override
    public <T> T transactAuthorizationForCard(String authorizationId, String cardId, Function<Account, T> action) {
        // Card ownership is fixed. The authorization callback still validates the card under the account lock.
        String accountId = cardOwners.get(cardId);
        if (accountId == null) {
            throw DomainException.missing("Card");
        }
        return transactAuthorization(authorizationId, accountId, action);
    }

    @Override
    public <T> T transactCard(String cardId, String expectedAccountId, Function<Account, T> action) {
        return transactIndexed(cardOwners, cardId, expectedAccountId, "Card", action);
    }

    private <T> T transactIndexed(ConcurrentMap<String, String> owners, String key,
                                  String expectedAccountId, String resource, Function<Account, T> action) {
        AtomicReference<T> result = new AtomicReference<>();
        owners.compute(key, (id, owner) -> {
            if (owner == null && expectedAccountId == null) {
                throw DomainException.missing(resource);
            }
            if (owner != null && expectedAccountId != null && !owner.equals(expectedAccountId)) {
                throw DomainException.conflict("ID_CONFLICT", resource + " ID belongs to another account.");
            }
            String accountId = owner == null ? expectedAccountId : owner;
            result.set(transact(accountId, action));
            return accountId;
        });
        return result.get();
    }

    private static final class AccountSlot {
        private Account account;

        private AccountSlot(Account account) {
            this.account = account;
        }

        private synchronized <T> T apply(Function<Account, T> action) {
            Account workingCopy = account.copy();
            T result = action.apply(workingCopy);
            account = workingCopy;
            return result;
        }
    }
}
