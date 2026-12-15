package com.cardguard.account;

import java.util.List;

import com.cardguard.account.AccountService.AccountStatus;
import com.cardguard.account.AccountService.CreateAccount;
import com.cardguard.ledger.LedgerEntry;
import com.cardguard.lifecycle.LifecycleTransaction;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {
    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Balance create(@RequestBody CreateAccount command) {
        return accounts.create(command);
    }

    @GetMapping("/{id}/balance")
    public Balance balance(@PathVariable String id) {
        return accounts.balance(id);
    }

    @PostMapping("/{id}/suspend")
    public AccountStatus suspend(@PathVariable String id) {
        return accounts.setActive(id, false);
    }

    @PostMapping("/{id}/activate")
    public AccountStatus activate(@PathVariable String id) {
        return accounts.setActive(id, true);
    }

    @GetMapping("/{id}/transactions")
    public List<LifecycleTransaction> transactions(@PathVariable String id) {
        return accounts.transactions(id);
    }

    @GetMapping("/{id}/ledger")
    public List<LedgerEntry> ledger(@PathVariable String id) {
        return accounts.ledger(id);
    }

    @GetMapping("/{id}/audit")
    public List<AuditEvent> audit(@PathVariable String id) {
        return accounts.audit(id);
    }
}
