package com.cardguard.account;

import java.time.Clock;
import java.util.List;
import java.util.Map;

import com.cardguard.common.Inputs;
import com.cardguard.ledger.LedgerEntry;
import com.cardguard.lifecycle.LifecycleTransaction;
import org.springframework.stereotype.Service;

@Service
public class AccountService {
    private final AccountStore store;
    private final Clock clock;

    public AccountService(AccountStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    public Balance create(CreateAccount command) {
        Account account = new Account(command.accountId(), command.currency(), command.postedBalanceMinor());
        account.appendAudit("ACCOUNT_CREATED", command.accountId(), clock.instant(),
                Map.of("postedBalanceMinor", command.postedBalanceMinor(), "currency", command.currency()));
        store.create(account);
        return account.balance();
    }

    public Balance balance(String accountId) {
        return store.transact(accountId, Account::balance);
    }

    public AccountStatus setActive(String accountId, boolean active) {
        return store.transact(accountId, account -> {
            account.setActive(active, clock.instant());
            return new AccountStatus(account.id(), account.active());
        });
    }

    public List<LifecycleTransaction> transactions(String accountId) {
        return store.transact(accountId, Account::transactions);
    }

    public List<LedgerEntry> ledger(String accountId) {
        return store.transact(accountId, Account::ledger);
    }

    public List<AuditEvent> audit(String accountId) {
        return store.transact(accountId, Account::audit);
    }

    public record AccountStatus(String accountId, boolean active) {
    }

    public record CreateAccount(String accountId, String currency, long postedBalanceMinor) {
        public CreateAccount {
            Inputs.syntheticId(accountId, "accountId");
            Inputs.currency(currency);
            Inputs.openingBalance(postedBalanceMinor);
        }
    }
}
