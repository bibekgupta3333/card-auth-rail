package com.cardguard.infrastructure;

import com.cardguard.account.AccountService;
import com.cardguard.account.InMemoryAccountStore;
import com.cardguard.authorization.AuthorizationService;
import com.cardguard.authorization.DecisionEngine;
import com.cardguard.card.CardService;
import com.cardguard.contracts.v1.AuthorizationRequest;
import com.cardguard.contracts.v1.AuthorizationResponse;
import com.cardguard.contracts.v1.LifecycleRequest;
import com.cardguard.contracts.v1.TransactionResponse;
import com.cardguard.fraud.FraudEngine;
import com.cardguard.infrastructure.grpc.GrpcAuthorizationEndpoint;
import com.cardguard.lifecycle.LifecycleService;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GrpcAuthorizationEndpointTest {
    @Test
    void sharesDomainStateAndValidationAcrossUnaryOperations() {
        var store = new InMemoryAccountStore();
        var clock = Clock.fixed(Instant.parse("2026-12-14T15:00:00Z"), ZoneOffset.UTC);
        var accounts = new AccountService(store, clock);
        accounts.create(new AccountService.CreateAccount("SYN-ACCOUNT-GRPC", "USD", 10_000));
        new CardService(store, clock).create(new CardService.CreateCard("SYN-CARD-GRPC", "SYN-ACCOUNT-GRPC"));
        var meters = new SimpleMeterRegistry();
        try {
            var endpoint = new GrpcAuthorizationEndpoint(
                    new AuthorizationService(store, clock, new DecisionEngine(), new FraudEngine(), meters),
                    new LifecycleService(store, clock));
            var request = AuthorizationRequest.newBuilder()
                    .setAuthorizationId("auth_grpc_one").setCardId("SYN-CARD-GRPC").setMerchantId("merchant_grpc")
                    .setMerchantCategoryCode("5734").setAmountMinor(8_000).setCurrency("USD").setCountry("US").build();
            var approval = new UnaryResult<AuthorizationResponse>();
            endpoint.authorize(request, approval);
            assertThat(approval.completed).isTrue();
            assertThat(approval.value.getDecision()).isEqualTo("APPROVED");
            assertThat(approval.value.getRulesList()).isNotEmpty();

            var replay = new UnaryResult<AuthorizationResponse>();
            endpoint.authorize(request, replay);
            assertThat(replay.value).isEqualTo(approval.value);

            var conflict = new UnaryResult<AuthorizationResponse>();
            endpoint.authorize(request.toBuilder().setAmountMinor(8_001).build(), conflict);
            assertThat(Status.fromThrowable(conflict.error).getCode()).isEqualTo(Status.Code.ALREADY_EXISTS);

            var clearing = new UnaryResult<TransactionResponse>();
            endpoint.clear(LifecycleRequest.newBuilder().setAuthorizationId("auth_grpc_one")
                    .setOperationId("clear_grpc_one").build(), clearing);
            assertThat(clearing.completed).isTrue();
            assertThat(clearing.value.getPostedBalanceMinor()).isEqualTo(2_000);
            assertThat(accounts.ledger("SYN-ACCOUNT-GRPC")).hasSize(2);
        } finally {
            meters.close();
        }
    }

    private static final class UnaryResult<T> implements StreamObserver<T> {
        private T value;
        private Throwable error;
        private boolean completed;

        @Override
        public void onNext(T value) {
            this.value = value;
        }

        @Override
        public void onError(Throwable error) {
            this.error = error;
        }

        @Override
        public void onCompleted() {
            completed = true;
        }
    }
}
