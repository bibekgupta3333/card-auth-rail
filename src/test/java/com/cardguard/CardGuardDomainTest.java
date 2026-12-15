package com.cardguard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import com.cardguard.account.AccountService;
import com.cardguard.account.AccountService.CreateAccount;
import com.cardguard.account.InMemoryAccountStore;
import com.cardguard.authorization.AuthorizationCommand;
import com.cardguard.authorization.AuthorizationDecision;
import com.cardguard.authorization.AuthorizationService;
import com.cardguard.authorization.DecisionEngine;
import com.cardguard.authorization.ReasonCode;
import com.cardguard.card.CardService;
import com.cardguard.card.CardService.CreateCard;
import com.cardguard.common.DomainException;
import com.cardguard.fraud.FraudEngine;
import com.cardguard.ledger.LedgerEntry;
import com.cardguard.lifecycle.LifecycleCommand;
import com.cardguard.lifecycle.LifecycleService;
import com.cardguard.policy.SpendPolicy;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CardGuardDomainTest {
    private static final String ACCOUNT = "SYN-ACCOUNT-TEST";
    private static final String CARD = "SYN-CARD-TEST";
    private static final Instant NOW = Instant.parse("2026-12-14T18:00:00Z");
    private static final long OPENING = 100_000;

    private AccountService accounts;
    private CardService cards;
    private AuthorizationService authorizations;
    private LifecycleService lifecycle;

    @BeforeEach
    void createSyntheticAccount() {
        var store = new InMemoryAccountStore();
        var clock = Clock.fixed(NOW, ZoneOffset.UTC);
        accounts = new AccountService(store, clock);
        cards = new CardService(store, clock);
        authorizations = new AuthorizationService(store, clock, new DecisionEngine(), new FraudEngine(),
                new SimpleMeterRegistry());
        lifecycle = new LifecycleService(store, clock);
        accounts.create(new CreateAccount(ACCOUNT, "USD", OPENING));
        cards.create(new CreateCard(CARD, ACCOUNT));
        cards.updatePolicy(CARD, new SpendPolicy(OPENING, OPENING * 2, OPENING * 2, Set.of("7995"),
                Set.of(), Set.of("US"), 100, 101));
    }

    @Test
    void concurrentReservationsCannotOverspend() throws Exception {
        List<Callable<AuthorizationDecision>> requests = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            var command = command("auth_race_" + i, 8_000, "5734");
            requests.add(() -> authorizations.authorize(command));
        }
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = executor.invokeAll(requests);
            int approved = 0;
            for (var future : futures) {
                var decision = future.get();
                if (decision.reasonCode() == ReasonCode.APPROVED) {
                    approved++;
                } else {
                    assertThat(decision.reasonCode()).isEqualTo(ReasonCode.INSUFFICIENT_FUNDS);
                }
            }
            assertThat(approved).isEqualTo(12);
        }
        assertThat(accounts.balance(ACCOUNT).availableBalanceMinor()).isEqualTo(4_000);
        assertThat(accounts.balance(ACCOUNT).reservedAmountMinor()).isEqualTo(96_000);
    }

    @Test
    void concurrentRetriesReturnAnIdenticalDecisionAndOneAuditEvent() throws Exception {
        var request = command("auth_replay", 25_000, "5734");
        List<Callable<AuthorizationDecision>> requests = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            requests.add(() -> authorizations.authorize(request));
        }
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = executor.invokeAll(requests);
            var decision = futures.getFirst().get();
            for (var future : futures) {
                assertThat(future.get()).isEqualTo(decision);
            }
        }
        assertThat(accounts.balance(ACCOUNT).reservedAmountMinor()).isEqualTo(25_000);
        assertThat(accounts.audit(ACCOUNT)).filteredOn(event -> event.referenceId().equals("auth_replay"))
                .hasSize(1);
        var conflict = assertThrows(DomainException.class,
                () -> authorizations.authorize(command("auth_replay", 25_001, "5734")));
        assertThat(conflict.code()).isEqualTo("ID_CONFLICT");
    }

    @Test
    void clearingReversalAndRefundMaintainBalancesAndBalancedJournals() {
        authorizations.authorize(command("auth_first", 20_000, "5734"));
        authorizations.authorize(command("auth_second", 30_000, "5734"));
        assertBalance(100_000, 50_000, 50_000);

        var clear = new LifecycleCommand("clear_first", null);
        var cleared = lifecycle.clear("auth_first", clear);
        assertBalance(80_000, 30_000, 50_000);
        assertThat(lifecycle.clear("auth_first", clear)).isEqualTo(cleared);
        assertThatThrownBy(() -> lifecycle.clear("auth_first", new LifecycleCommand("clear_duplicate", null)))
                .isInstanceOf(DomainException.class);
        assertBalance(80_000, 30_000, 50_000);

        lifecycle.reverse("auth_second", new LifecycleCommand("reverse_second", null));
        assertBalance(80_000, 0, 80_000);
        lifecycle.refund("auth_first", new LifecycleCommand("refund_first", 10_000L));
        assertBalance(90_000, 0, 90_000);
        assertThatThrownBy(() -> lifecycle.refund("auth_first", new LifecycleCommand("refund_excess", 10_001L)))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> lifecycle.refund("auth_first", new LifecycleCommand("refund_first", 1L)))
                .isInstanceOf(DomainException.class);

        assertThat(accounts.transactions(ACCOUNT)).hasSize(3);
        var entries = accounts.ledger(ACCOUNT);
        assertThat(entries).hasSize(4);
        assertBalanced(entries, "clear_first", 20_000);
        assertBalanced(entries, "refund_first", 10_000);
    }

    @Test
    void latestPolicyControlsNewAttemptsWhilePriorDeclinesAreReplayed() {
        var blocked = command("auth_blocked", 100, "7995");
        var declined = authorizations.authorize(blocked);
        assertThat(declined.reasonCode()).isEqualTo(ReasonCode.MCC_BLOCKED);
        assertThat(declined.rules().getLast().passed()).isFalse();

        cards.freeze(CARD);
        assertThat(authorizations.authorize(command("auth_frozen", 100, "5734")).reasonCode())
                .isEqualTo(ReasonCode.CARD_FROZEN);
        cards.unfreeze(CARD);
        cards.updatePolicy(CARD, new SpendPolicy(10_000, 10_000, 10_000, Set.of(),
                Set.of(), Set.of("US"), 100, 101));

        assertThat(authorizations.authorize(blocked)).isEqualTo(declined);
        assertThat(authorizations.authorize(command("auth_new", 100, "7995")).reasonCode())
                .isEqualTo(ReasonCode.APPROVED);
        assertThat(accounts.audit(ACCOUNT)).filteredOn(event -> event.eventType().equals("AUTHORIZATION_DECLINED"))
                .hasSize(2);
    }

    @Test
    void accountSuspensionAndCardTerminationFailClosedWithoutReleasingHolds() {
        assertThat(authorizations.authorize(command("auth_before_suspend", 1_000, "5734")).reasonCode())
                .isEqualTo(ReasonCode.APPROVED);
        accounts.setActive(ACCOUNT, false);
        assertThat(authorizations.authorize(command("auth_suspended", 1_000, "5734")).reasonCode())
                .isEqualTo(ReasonCode.ACCOUNT_SUSPENDED);
        accounts.setActive(ACCOUNT, true);
        cards.terminate(CARD);
        assertThat(authorizations.authorize(command("auth_terminated", 1_000, "5734")).reasonCode())
                .isEqualTo(ReasonCode.CARD_TERMINATED);
        assertThatThrownBy(() -> cards.unfreeze(CARD)).isInstanceOf(DomainException.class);
        assertBalance(100_000, 1_000, 99_000);
        lifecycle.reverse("auth_before_suspend", new LifecycleCommand("reverse_terminated", null));
        assertBalance(100_000, 0, 100_000);
    }

    @Test
    void fraudScoreUsesExplainableSignalsWhileVelocityIgnoresEventTime() {
        cards.updatePolicy(CARD, new SpendPolicy(1_000, 20_000, 20_000, Set.of(), Set.of(), Set.of(), 100, 70));
        assertThat(authorizations.authorize(command("auth_us", 50, "5734")).reasonCode()).isEqualTo(ReasonCode.APPROVED);
        var abroad = new AuthorizationCommand("auth_ca", CARD, "merchant_new", "5734", 900, "USD", "CA",
                NOW.minusSeconds(86_400));
        var scored = authorizations.authorize(abroad);
        assertThat(scored.reasonCode()).isEqualTo(ReasonCode.FRAUD_SUSPECTED);
        assertThat(scored.fraudScore()).isEqualTo(95);
        assertThat(scored.fraudSignals()).extracting(FraudEngine.FraudSignal::signal)
                .contains("RAPID_COUNTRY_CHANGE", "LARGE_TRANSACTION", "NEW_MERCHANT");
    }

    private void assertBalance(long posted, long reserved, long available) {
        var balance = accounts.balance(ACCOUNT);
        assertThat(balance.postedBalanceMinor()).isEqualTo(posted);
        assertThat(balance.reservedAmountMinor()).isEqualTo(reserved);
        assertThat(balance.availableBalanceMinor()).isEqualTo(available);
    }

    private static void assertBalanced(List<LedgerEntry> entries, String operationId, long amount) {
        var journal = entries.stream().filter(entry -> entry.operationId().equals(operationId)).toList();
        assertThat(journal).hasSize(2);
        assertThat(journal.stream().mapToLong(LedgerEntry::debitMinor).sum()).isEqualTo(amount);
        assertThat(journal.stream().mapToLong(LedgerEntry::creditMinor).sum()).isEqualTo(amount);
    }

    private static AuthorizationCommand command(String id, long amount, String mcc) {
        return new AuthorizationCommand(id, CARD, "merchant_test", mcc, amount, "USD", "US", NOW);
    }
}
