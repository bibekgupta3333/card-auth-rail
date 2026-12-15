package com.cardguard.infrastructure.redis;

import com.cardguard.account.Account;
import com.cardguard.account.AccountStore;
import com.cardguard.common.DomainException;
import com.cardguard.infrastructure.audit.AuditCodec;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(name = "cardguard.store", havingValue = "redis")
public class RedisAccountStore implements AccountStore {
    private static final int MAX_ATTEMPTS = 32;
    private static final RedisScript<Long> COMMIT =
            RedisScript.of(new ClassPathResource("redis/commit-account.lua"), Long.class);
    private static final List<String> KEYS = List.of(RedisKeys.STATE, RedisKeys.STREAM);
    private final StringRedisTemplate redis;
    private final HashOperations<String, String, String> state;
    private final AuditCodec codec;
    private final RedisStoreIdentity identity;

    public RedisAccountStore(StringRedisTemplate redis, AuditCodec codec, RedisStoreIdentity identity) {
        this.redis = redis;
        this.state = redis.opsForHash();
        this.codec = codec;
        this.identity = identity;
    }

    @Override
    public void create(Account account) {
        guard(() -> {
            Account.Snapshot snapshot = account.snapshot();
            if (!commit(account.id(), "", snapshot, creationField(account.id()), "", 0)) {
                if (read(accountField(account.id())).isEmpty()) {
                    throw unavailable();
                }
                throw DomainException.conflict("ALREADY_EXISTS", "Account already exists.");
            }
            return null;
        });
    }

    @Override
    public <T> T transact(String accountId, Function<Account, T> action) {
        return guard(() -> update(accountId, "", "", action));
    }

    @Override
    public <T> T transactAuthorization(String authorizationId, String expectedAccountId, Function<Account, T> action) {
        return transactIndexed("authorization:" + authorizationId, expectedAccountId, "Authorization", action);
    }

    @Override
    public <T> T transactAuthorizationForCard(String authorizationId, String cardId, Function<Account, T> action) {
        return guard(() -> update(resolveOwner("card:" + cardId, "Card"),
                "authorization:" + authorizationId, "Authorization", action));
    }

    @Override
    public <T> T transactCard(String cardId, String expectedAccountId, Function<Account, T> action) {
        return transactIndexed("card:" + cardId, expectedAccountId, "Card", action);
    }

    private <T> T transactIndexed(String index, String expectedAccountId, String resource,
            Function<Account, T> action) {
        return guard(() -> {
            if (expectedAccountId == null) {
                return update(resolveOwner(index, resource), "", "", action);
            }
            return update(expectedAccountId, index, resource, action);
        });
    }

    private String resolveOwner(String index, String resource) {
        String owner = read(index);
        if (owner.isEmpty()) {
            throw DomainException.missing(resource);
        }
        return owner;
    }

    private <T> T update(String accountId, String index, String resource, Function<Account, T> action) {
        String snapshot = accountField(accountId);
        boolean indexed = !index.isEmpty();
        List<String> fields = indexed ? List.of(RedisStoreIdentity.FIELD, snapshot, index)
                : List.of(RedisStoreIdentity.FIELD, snapshot);
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            List<String> values = readFields(fields);
            String existingOwner = indexed ? Objects.toString(values.get(2), "") : "";
            if (!existingOwner.isEmpty() && !existingOwner.equals(accountId)) {
                throw DomainException.conflict("ID_CONFLICT", resource + " ID belongs to another account.");
            }

            String before = Objects.toString(values.get(1), "");
            if (before.isEmpty()) {
                if (!read(creationField(accountId)).isEmpty()) {
                    throw unavailable();
                }
                throw DomainException.missing("Account");
            }
            Account.Snapshot original = codec.decode(before, Account.Snapshot.class);
            Account account = Account.restore(original);
            T result = action.apply(account);
            Account.Snapshot updated = account.snapshot();
            boolean newIndex = !index.isEmpty() && existingOwner.isEmpty();
            if (original.equals(updated) && !newIndex) {
                return result;
            }
            if (commit(accountId, before, updated, index, existingOwner, original.audit().size())) {
                return result;
            }
        }
        throw unavailable();
    }

    private boolean commit(String accountId, String before, Account.Snapshot updated, String index,
            String existingOwner, int previousAuditSize) {
        String events = codec.encode(updated.audit().subList(previousAuditSize, updated.audit().size()));
        Long committed = redis.execute(COMMIT, KEYS, accountField(accountId), before, codec.encode(updated),
                index, existingOwner, accountId, events, identity.value());
        if (Long.valueOf(-1).equals(committed)) {
            throw unavailable();
        }
        return Long.valueOf(1).equals(committed);
    }

    private String read(String field) {
        return Objects.toString(readFields(List.of(RedisStoreIdentity.FIELD, field)).get(1), "");
    }

    private List<String> readFields(List<String> fields) {
        List<String> values = state.multiGet(RedisKeys.STATE, fields);
        if (!identity.value().equals(values.getFirst())) {
            throw unavailable();
        }
        return values;
    }

    private static String creationField(String accountId) {
        return "created:" + accountId;
    }

    private static String accountField(String accountId) {
        return "account:" + accountId;
    }

    private static <T> T guard(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (DataAccessException exception) {
            throw unavailable();
        }
    }

    private static DomainException unavailable() {
        return new DomainException(DomainException.Kind.UNAVAILABLE, "SYSTEM_UNAVAILABLE",
                "The account store could not safely complete the operation. Retry with the same request ID.");
    }
}
