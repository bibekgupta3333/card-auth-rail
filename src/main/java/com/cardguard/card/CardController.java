package com.cardguard.card;

import com.cardguard.card.CardService.CreateCard;
import com.cardguard.policy.SpendPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cards")
public class CardController {
    private final CardService cards;

    public CardController(CardService cards) {
        this.cards = cards;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Card create(@RequestBody CreateCard command) {
        return cards.create(command);
    }

    @GetMapping("/{id}")
    public Card get(@PathVariable String id) {
        return cards.get(id);
    }

    @PostMapping("/{id}/freeze")
    public Card freeze(@PathVariable String id) {
        return cards.freeze(id);
    }

    @PostMapping("/{id}/unfreeze")
    public Card unfreeze(@PathVariable String id) {
        return cards.unfreeze(id);
    }

    @PostMapping("/{id}/terminate")
    public Card terminate(@PathVariable String id) {
        return cards.terminate(id);
    }

    @PutMapping("/{id}/policy")
    public Card updatePolicy(@PathVariable String id, @RequestBody SpendPolicy policy) {
        return cards.updatePolicy(id, policy);
    }
}
