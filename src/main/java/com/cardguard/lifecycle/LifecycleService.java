package com.cardguard.lifecycle;

import static com.cardguard.lifecycle.LifecycleTransaction.Type.CLEARED;
import static com.cardguard.lifecycle.LifecycleTransaction.Type.REFUNDED;
import static com.cardguard.lifecycle.LifecycleTransaction.Type.REVERSED;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

import com.cardguard.account.Account;
import com.cardguard.account.AccountStore;
import com.cardguard.authorization.AuthorizationRecord;
import com.cardguard.common.DomainException;
import org.springframework.stereotype.Service;

@Service
public class LifecycleService {
    private final AccountStore store;
    private final Clock clock;

    public LifecycleService(AccountStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    public LifecycleTransaction clear(String authorizationId, LifecycleCommand command) {
        return process(authorizationId, command, CLEARED);
    }

    public LifecycleTransaction reverse(String authorizationId, LifecycleCommand command) {
        return process(authorizationId, command, REVERSED);
    }

    public LifecycleTransaction refund(String authorizationId, LifecycleCommand command) {
        return process(authorizationId, command, REFUNDED);
    }

    private LifecycleTransaction process(String authorizationId, LifecycleCommand command,
                                         LifecycleTransaction.Type type) {
        return store.transactAuthorization(authorizationId, null,
                account -> apply(account, authorizationId, command, type));
    }

    private LifecycleTransaction apply(Account account, String authorizationId, LifecycleCommand command,
                                       LifecycleTransaction.Type type) {
        Account.Operation existing = account.operation(command.operationId());
        if (existing != null) {
            var transaction = existing.transaction();
            if (!existing.command().equals(command) || !transaction.authorizationId().equals(authorizationId)
                    || transaction.type() != type) {
                throw DomainException.conflict("ID_CONFLICT", "Operation ID was already used for a different request.");
            }
            return transaction;
        }
        AuthorizationRecord record = account.authorization(authorizationId);
        Instant now = clock.instant();
        long amount = type == REFUNDED ? refundAmount(record, command) : fullHoldAmount(record, command);
        switch (type) {
            case CLEARED -> account.clear(record, command.operationId(), now);
            case REVERSED -> account.reverse(record);
            case REFUNDED -> account.refund(record, command.operationId(), amount, now);
        }
        var balance = account.balance();
        var transaction = new LifecycleTransaction(command.operationId(), authorizationId, type, amount,
                balance.postedBalanceMinor(), balance.reservedAmountMinor(), balance.availableBalanceMinor(), now);
        account.recordOperation(command, transaction);
        account.appendAudit(type.name(), command.operationId(), now,
                Map.of("authorizationId", authorizationId, "amountMinor", amount,
                        "currency", account.currency(), "postedBalanceMinor", balance.postedBalanceMinor(),
                        "reservedAmountMinor", balance.reservedAmountMinor(),
                        "availableBalanceMinor", balance.availableBalanceMinor()));
        return transaction;
    }

    private static long fullHoldAmount(AuthorizationRecord record, LifecycleCommand command) {
        if (record.status() != AuthorizationRecord.Status.HELD) {
            throw DomainException.conflict("HOLD_NOT_ACTIVE", "Authorization has no active hold.");
        }
        long amount = record.command().amountMinor();
        if (command.amountMinor() != null && command.amountMinor() != amount) {
            throw DomainException.invalid("Clearing and reversal require the full authorized amount.");
        }
        return amount;
    }

    private static long refundAmount(AuthorizationRecord record, LifecycleCommand command) {
        if (record.status() != AuthorizationRecord.Status.CLEARED) {
            throw DomainException.conflict("AUTHORIZATION_NOT_CLEARED", "Only cleared authorizations can be refunded.");
        }
        long remaining = record.command().amountMinor() - record.refundedAmountMinor();
        long amount = command.amountMinor() == null ? remaining : command.amountMinor();
        if (amount <= 0 || amount > remaining) {
            throw DomainException.conflict("REFUND_EXCEEDS_CLEARING", "Refund would exceed the cleared amount.");
        }
        return amount;
    }
}
