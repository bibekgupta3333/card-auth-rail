package com.cardguard.account;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.cardguard.authorization.AuthorizationRecord;
import com.cardguard.card.Card;
import com.cardguard.common.DomainException;
import com.cardguard.ledger.LedgerEntry;
import com.cardguard.lifecycle.LifecycleCommand;
import com.cardguard.lifecycle.LifecycleTransaction;

public final class Account {
    private final String id;
    private final String currency;
    private boolean active;
    private long postedMinor;
    private long reservedMinor;
    private final Map<String, Card> cards;
    private final Map<String, AuthorizationRecord> authorizations;
    private final Map<String, Operation> operations;
    private final List<LifecycleTransaction> transactions;
    private final List<LedgerEntry> ledger;
    private final List<AuditEvent> audit;
    private final Map<String, Long> daily;
    private final Map<String, Long> monthly;
    private final Map<String, List<Attempt>> attemptsByCard;
    private final Set<String> approvedMerchants;

    public Account(String id, String currency, long postedMinor) {
        this(new Snapshot(id, currency, true, postedMinor, 0, Map.of(), Map.of(), Map.of(),
                List.of(), List.of(), List.of(), Map.of(), Map.of(), Map.of(), Set.of()));
    }

    private Account(Snapshot state) {
        id = state.id();
        currency = state.currency();
        active = state.active();
        postedMinor = state.postedMinor();
        reservedMinor = state.reservedMinor();
        cards = new HashMap<>(state.cards());
        authorizations = new HashMap<>(state.authorizations());
        operations = new HashMap<>(state.operations());
        transactions = new ArrayList<>(state.transactions());
        ledger = new ArrayList<>(state.ledger());
        audit = new ArrayList<>(state.audit());
        daily = new HashMap<>(state.daily());
        monthly = new HashMap<>(state.monthly());
        attemptsByCard = new HashMap<>(state.attemptsByCard());
        approvedMerchants = new HashSet<>(state.approvedMerchants());
    }

    public String id() {
        return id;
    }

    public String currency() {
        return currency;
    }

    public boolean active() {
        return active;
    }

    public void setActive(boolean active, Instant timestamp) {
        if (this.active != active) {
            this.active = active;
            appendAudit(active ? "ACCOUNT_ACTIVATED" : "ACCOUNT_SUSPENDED", id, timestamp, Map.of());
        }
    }

    public Balance balance() {
        return new Balance(id, currency, postedMinor, reservedMinor, postedMinor - reservedMinor);
    }

    public Card card(String cardId) {
        Card card = cards.get(cardId);
        if (card == null) {
            throw DomainException.missing("Card");
        }
        return card;
    }

    public void addCard(Card card) {
        if (cards.putIfAbsent(card.cardId(), card) != null) {
            throw DomainException.conflict("ALREADY_EXISTS", "Card already exists.");
        }
    }

    public void updateCard(Card card) {
        cards.put(card.cardId(), card);
    }

    public AuthorizationRecord findAuthorization(String authorizationId) {
        return authorizations.get(authorizationId);
    }

    public AuthorizationRecord authorization(String authorizationId) {
        AuthorizationRecord record = findAuthorization(authorizationId);
        if (record == null) {
            throw DomainException.missing("Authorization");
        }
        return record;
    }

    public void recordAuthorization(AuthorizationRecord record) {
        var command = record.command();
        if (record.status() == AuthorizationRecord.Status.HELD) {
            long amount = command.amountMinor();
            changeSpend(record.receivedAt(), amount);
            reservedMinor += amount;
            approvedMerchants.add(command.merchantId());
        }
        List<Attempt> attempts = new ArrayList<>(recentAttempts(command.cardId(), record.receivedAt()));
        attempts.add(new Attempt(record.receivedAt(), command.country(),
                record.status() == AuthorizationRecord.Status.DECLINED));
        attemptsByCard.put(command.cardId(), List.copyOf(attempts));
        authorizations.put(command.authorizationId(), record);
    }

    public BudgetUsage budgetUsage(Instant timestamp) {
        return new BudgetUsage(daily.getOrDefault(day(timestamp), 0L), monthly.getOrDefault(month(timestamp), 0L));
    }

    public List<Attempt> recentAttempts(String cardId, Instant timestamp) {
        Instant cutoff = timestamp.minusSeconds(300);
        return attemptsByCard.getOrDefault(cardId, List.of()).stream()
                .filter(attempt -> attempt.timestamp().isAfter(cutoff)).toList();
    }

    public boolean newMerchant(String merchantId) {
        return !approvedMerchants.contains(merchantId);
    }

    public Operation operation(String operationId) {
        return operations.get(operationId);
    }

    public void recordOperation(LifecycleCommand command, LifecycleTransaction transaction) {
        operations.put(command.operationId(), new Operation(command, transaction));
        transactions.add(transaction);
    }

    public void clear(AuthorizationRecord record, String operationId, Instant timestamp) {
        long amount = record.command().amountMinor();
        String authorizationId = record.command().authorizationId();
        ledger.addAll(LedgerEntry.clearing(operationId, authorizationId, currency, amount, timestamp));
        reservedMinor -= amount;
        postedMinor -= amount;
        authorizations.put(authorizationId, record.transitionTo(AuthorizationRecord.Status.CLEARED));
    }

    public void reverse(AuthorizationRecord record) {
        long amount = record.command().amountMinor();
        changeSpend(record.receivedAt(), -amount);
        reservedMinor -= amount;
        authorizations.put(record.command().authorizationId(), record.transitionTo(AuthorizationRecord.Status.REVERSED));
    }

    public void refund(AuthorizationRecord record, String operationId, long amount, Instant timestamp) {
        String authorizationId = record.command().authorizationId();
        ledger.addAll(LedgerEntry.refund(operationId, authorizationId, currency, amount, timestamp));
        postedMinor += amount;
        authorizations.put(authorizationId, record.refund(amount));
    }

    public void appendAudit(String eventType, String referenceId, Instant timestamp, Map<String, Object> details) {
        long version = (long) audit.size() + 1;
        audit.add(new AuditEvent(id + ":" + version, id, eventType, referenceId, timestamp, version, details));
    }

    public List<LifecycleTransaction> transactions() {
        return List.copyOf(transactions);
    }

    public List<LedgerEntry> ledger() {
        return List.copyOf(ledger);
    }

    public List<AuditEvent> audit() {
        return List.copyOf(audit);
    }

    public Snapshot snapshot() {
        return new Snapshot(id, currency, active, postedMinor, reservedMinor, Map.copyOf(cards),
                Map.copyOf(authorizations), Map.copyOf(operations), List.copyOf(transactions),
                List.copyOf(ledger), List.copyOf(audit), Map.copyOf(daily), Map.copyOf(monthly),
                Map.copyOf(attemptsByCard), Set.copyOf(approvedMerchants));
    }

    public static Account restore(Snapshot state) {
        return new Account(state);
    }

    Account copy() {
        return new Account(new Snapshot(id, currency, active, postedMinor, reservedMinor, cards, authorizations, operations,
                transactions, ledger, audit, daily, monthly, attemptsByCard, approvedMerchants));
    }

    private void changeSpend(Instant timestamp, long change) {
        daily.merge(day(timestamp), change, Math::addExact);
        monthly.merge(month(timestamp), change, Math::addExact);
    }

    private static String day(Instant timestamp) {
        return timestamp.atZone(ZoneOffset.UTC).toLocalDate().toString();
    }

    private static String month(Instant timestamp) {
        return YearMonth.from(timestamp.atZone(ZoneOffset.UTC)).toString();
    }

    public record BudgetUsage(long dailyMinor, long monthlyMinor) {
    }

    public record Attempt(Instant timestamp, String country, boolean declined) {
    }

    public record Operation(LifecycleCommand command, LifecycleTransaction transaction) {
    }

    public record Snapshot(String id, String currency, boolean active, long postedMinor, long reservedMinor,
                           Map<String, Card> cards, Map<String, AuthorizationRecord> authorizations,
                           Map<String, Operation> operations, List<LifecycleTransaction> transactions,
                           List<LedgerEntry> ledger, List<AuditEvent> audit, Map<String, Long> daily,
                           Map<String, Long> monthly, Map<String, List<Attempt>> attemptsByCard,
                           Set<String> approvedMerchants) {
    }
}
