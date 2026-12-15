package com.cardguard.authorization;

import com.cardguard.lifecycle.LifecycleCommand;
import com.cardguard.lifecycle.LifecycleService;
import com.cardguard.lifecycle.LifecycleTransaction;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/authorizations")
public class AuthorizationController {
    private final AuthorizationService authorizations;
    private final LifecycleService lifecycle;

    public AuthorizationController(AuthorizationService authorizations, LifecycleService lifecycle) {
        this.authorizations = authorizations;
        this.lifecycle = lifecycle;
    }

    @PostMapping
    public AuthorizationDecision authorize(@RequestBody AuthorizationCommand command) {
        return authorizations.authorize(command);
    }

    @GetMapping("/{id}")
    public AuthorizationDecision get(@PathVariable String id) {
        return authorizations.get(id);
    }

    @PostMapping("/{id}/clear")
    public LifecycleTransaction clear(@PathVariable String id, @RequestBody LifecycleCommand command) {
        return lifecycle.clear(id, command);
    }

    @PostMapping("/{id}/reverse")
    public LifecycleTransaction reverse(@PathVariable String id, @RequestBody LifecycleCommand command) {
        return lifecycle.reverse(id, command);
    }

    @PostMapping("/{id}/refund")
    public LifecycleTransaction refund(@PathVariable String id, @RequestBody LifecycleCommand command) {
        return lifecycle.refund(id, command);
    }
}
