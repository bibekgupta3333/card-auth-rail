package com.cardguard.authorization;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import com.cardguard.account.Account;
import com.cardguard.account.Account.Attempt;
import com.cardguard.account.AccountStore;
import com.cardguard.card.Card;
import com.cardguard.common.DomainException;
import com.cardguard.fraud.FraudEngine;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;

@Service
public class AuthorizationService {
    private final AccountStore store;
    private final Clock clock;
    private final DecisionEngine engine;
    private final FraudEngine fraudEngine;
    private final MeterRegistry meters;

    public AuthorizationService(AccountStore store, Clock clock, DecisionEngine engine,
                                FraudEngine fraudEngine, MeterRegistry meters) {
        this.store = store;
        this.clock = clock;
        this.engine = engine;
        this.fraudEngine = fraudEngine;
        this.meters = meters;
    }

    public AuthorizationDecision authorize(AuthorizationCommand command) {
        long started = System.nanoTime();
        String outcome = "error";
        try {
            String accountId = store.transactCard(command.cardId(), null, Account::id);
            AuthorizationDecision decision = store.transactAuthorization(command.authorizationId(), accountId,
                    account -> evaluate(account, command, started));
            outcome = decision.decision().name().toLowerCase(Locale.ROOT);
            meters.counter("cardguard.authorization.decisions", "decision", decision.decision().name(),
                    "reason", decision.reasonCode().name()).increment();
            return decision;
        } finally {
            meters.timer("cardguard.authorization", "outcome", outcome)
                    .record(System.nanoTime() - started, TimeUnit.NANOSECONDS);
        }
    }

    public AuthorizationDecision get(String authorizationId) {
        return store.transactAuthorization(authorizationId, null,
                account -> account.authorization(authorizationId).decision());
    }

    private AuthorizationDecision evaluate(Account account, AuthorizationCommand command, long started) {
        AuthorizationRecord existing = account.findAuthorization(command.authorizationId());
        if (existing != null) {
            if (!existing.command().equals(command)) {
                throw DomainException.conflict("ID_CONFLICT", "Authorization ID was already used for a different request.");
            }
            return existing.decision();
        }
        Instant now = clock.instant();
        Card card = account.card(command.cardId());
        long available = account.balance().availableBalanceMinor();
        var budget = account.budgetUsage(now);
        List<Attempt> attempts = account.recentAttempts(card.cardId(), now);
        Instant minuteCutoff = now.minusSeconds(60);
        long recentAttempts = attempts.stream().filter(attempt -> attempt.timestamp().isAfter(minuteCutoff)).count();
        long recentDeclines = attempts.stream().filter(Attempt::declined).count();
        String previousCountry = null;
        if (!attempts.isEmpty()) {
            Attempt previous = attempts.get(attempts.size() - 1);
            if (previous.timestamp().isAfter(minuteCutoff)) {
                previousCountry = previous.country();
            }
        }
        var fraud = fraudEngine.assess(command.country(), command.amountMinor(), card.policy().transactionLimitMinor(),
                account.newMerchant(command.merchantId()), recentAttempts, recentDeclines, previousCountry);
        var context = new AuthorizationContext(command, card, account.active(), account.currency(), available,
                budget.dailyMinor(), budget.monthlyMinor(), recentAttempts, fraud);
        List<RuleResult> trace = engine.evaluate(context);
        ReasonCode reason = trace.get(trace.size() - 1).reasonCode();
        boolean approved = reason == ReasonCode.APPROVED;
        long reserved = approved ? command.amountMinor() : 0;
        var decision = new AuthorizationDecision(command.authorizationId(),
                approved ? AuthorizationDecision.Decision.APPROVED : AuthorizationDecision.Decision.DECLINED,
                reason, reserved, available - reserved, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
                fraud.score(), trace, fraud.signals());
        var status = approved ? AuthorizationRecord.Status.HELD : AuthorizationRecord.Status.DECLINED;
        account.recordAuthorization(new AuthorizationRecord(command, decision, now, status, 0));
        account.appendAudit(approved ? "AUTHORIZATION_APPROVED" : "AUTHORIZATION_DECLINED", command.authorizationId(),
                now, Map.of("cardId", card.cardId(), "currency", account.currency(), "amountMinor", command.amountMinor(),
                        "reasonCode", reason.name(), "policyVersion", card.policyVersion(), "fraudScore", fraud.score(),
                        "reservedAmountMinor", reserved, "availableBalanceMinor", available - reserved));
        return decision;
    }
}
