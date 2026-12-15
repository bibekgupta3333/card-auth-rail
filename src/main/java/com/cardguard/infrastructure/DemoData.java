package com.cardguard.infrastructure;

import com.cardguard.account.AccountService;
import com.cardguard.account.AccountService.CreateAccount;
import com.cardguard.card.CardService;
import com.cardguard.card.CardService.CreateCard;
import com.cardguard.common.DomainException;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "cardguard.seed-demo", havingValue = "true", matchIfMissing = true)
public class DemoData implements ApplicationRunner {
    private final AccountService accounts;
    private final CardService cards;

    public DemoData(AccountService accounts, CardService cards) {
        this.accounts = accounts;
        this.cards = cards;
    }

    @Override
    public void run(ApplicationArguments args) {
        createUnlessPresent(() -> accounts.create(new CreateAccount("SYN-ACCOUNT-001", "USD", 250_000)));
        createUnlessPresent(() -> cards.create(new CreateCard("SYN-CARD-001", "SYN-ACCOUNT-001")));
    }

    private static void createUnlessPresent(Runnable create) {
        try {
            create.run();
        } catch (DomainException error) {
            if (!"ALREADY_EXISTS".equals(error.code())) {
                throw error;
            }
        }
    }
}
