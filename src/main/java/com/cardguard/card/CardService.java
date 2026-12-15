package com.cardguard.card;

import java.time.Clock;
import java.util.Map;

import com.cardguard.account.AccountStore;
import com.cardguard.common.DomainException;
import com.cardguard.common.Inputs;
import com.cardguard.policy.SpendPolicy;
import org.springframework.stereotype.Service;

@Service
public class CardService {
    private final AccountStore store;
    private final Clock clock;

    public CardService(AccountStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    public Card create(CreateCard command) {
        return store.transactCard(command.cardId(), command.accountId(), account -> {
            Card card = new Card(command.cardId(), account.id(), Card.Status.ACTIVE, SpendPolicy.defaults(), 1);
            account.addCard(card);
            account.appendAudit("CARD_CREATED", card.cardId(), clock.instant(), Map.of("policyVersion", card.policyVersion()));
            return card;
        });
    }

    public Card get(String cardId) {
        return store.transactCard(cardId, null, account -> account.card(cardId));
    }

    public Card freeze(String cardId) {
        return updateStatus(cardId, Card.Status.FROZEN);
    }

    public Card unfreeze(String cardId) {
        return updateStatus(cardId, Card.Status.ACTIVE);
    }

    public Card terminate(String cardId) {
        return updateStatus(cardId, Card.Status.TERMINATED);
    }

    public Card updatePolicy(String cardId, SpendPolicy policy) {
        return store.transactCard(cardId, null, account -> {
            Card current = account.card(cardId);
            if (current.policy().equals(policy)) {
                return current;
            }
            Card card = current.withPolicy(policy);
            account.updateCard(card);
            account.appendAudit("POLICY_UPDATED", cardId, clock.instant(),
                    Map.of("policyVersion", card.policyVersion()));
            return card;
        });
    }

    private Card updateStatus(String cardId, Card.Status status) {
        return store.transactCard(cardId, null, account -> {
            Card current = account.card(cardId);
            if (current.status() == status) {
                return current;
            }
            if (current.status() == Card.Status.TERMINATED) {
                throw DomainException.conflict("CARD_TERMINATED", "A terminated card cannot change status.");
            }
            Card card = current.withStatus(status);
            account.updateCard(card);
            account.appendAudit("CARD_STATUS_CHANGED", cardId, clock.instant(), Map.of("status", status.name()));
            return card;
        });
    }

    public record CreateCard(String cardId, String accountId) {
        public CreateCard {
            Inputs.syntheticId(cardId, "cardId");
            Inputs.syntheticId(accountId, "accountId");
        }
    }
}
