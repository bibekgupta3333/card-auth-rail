package com.cardguard.infrastructure.grpc;

import com.cardguard.authorization.AuthorizationCommand;
import com.cardguard.authorization.AuthorizationDecision;
import com.cardguard.authorization.AuthorizationService;
import com.cardguard.common.DomainException;
import com.cardguard.contracts.v1.AuthorizationRequest;
import com.cardguard.contracts.v1.AuthorizationResponse;
import com.cardguard.contracts.v1.CardAuthorizationServiceGrpc;
import com.cardguard.contracts.v1.FraudSignal;
import com.cardguard.contracts.v1.LifecycleRequest;
import com.cardguard.contracts.v1.RuleEvaluation;
import com.cardguard.contracts.v1.TransactionResponse;
import com.cardguard.lifecycle.LifecycleCommand;
import com.cardguard.lifecycle.LifecycleService;
import com.cardguard.lifecycle.LifecycleTransaction;
import com.google.protobuf.Timestamp;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.time.Instant;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GrpcAuthorizationEndpoint extends CardAuthorizationServiceGrpc.CardAuthorizationServiceImplBase {
    private static final Logger LOG = LoggerFactory.getLogger(GrpcAuthorizationEndpoint.class);
    private final AuthorizationService authorization;
    private final LifecycleService lifecycle;

    public GrpcAuthorizationEndpoint(AuthorizationService authorization, LifecycleService lifecycle) {
        this.authorization = authorization;
        this.lifecycle = lifecycle;
    }

    @Override
    public void authorize(AuthorizationRequest request, StreamObserver<AuthorizationResponse> observer) {
        respond(observer, () -> decisionResponse(authorization.authorize(new AuthorizationCommand(
                request.getAuthorizationId(), request.getCardId(), request.getMerchantId(),
                request.getMerchantCategoryCode(), request.getAmountMinor(), request.getCurrency(),
                request.getCountry(), request.hasTimestamp() ? instant(request.getTimestamp()) : null))));
    }

    @Override
    public void clear(LifecycleRequest request, StreamObserver<TransactionResponse> observer) {
        respond(observer, () -> transactionResponse(lifecycle.clear(request.getAuthorizationId(), command(request))));
    }

    @Override
    public void reverse(LifecycleRequest request, StreamObserver<TransactionResponse> observer) {
        respond(observer, () -> transactionResponse(lifecycle.reverse(request.getAuthorizationId(), command(request))));
    }

    @Override
    public void refund(LifecycleRequest request, StreamObserver<TransactionResponse> observer) {
        respond(observer, () -> transactionResponse(lifecycle.refund(request.getAuthorizationId(), command(request))));
    }

    private static AuthorizationResponse decisionResponse(AuthorizationDecision decision) {
        AuthorizationResponse.Builder response = AuthorizationResponse.newBuilder()
                .setAuthorizationId(decision.authorizationId())
                .setDecision(decision.decision().name())
                .setReasonCode(decision.reasonCode().name())
                .setReservedAmountMinor(decision.reservedAmountMinor())
                .setAvailableBalanceMinor(decision.availableBalanceMinor())
                .setProcessingTimeMs(decision.processingTimeMs())
                .setFraudScore(decision.fraudScore());
        for (var rule : decision.rules()) {
            response.addRules(RuleEvaluation.newBuilder().setRule(rule.rule()).setPassed(rule.passed())
                    .setReasonCode(rule.reasonCode().name()));
        }
        for (var signal : decision.fraudSignals()) {
            response.addFraudSignals(FraudSignal.newBuilder().setSignal(signal.signal()).setScore(signal.score()));
        }
        return response.build();
    }

    private static LifecycleCommand command(LifecycleRequest request) {
        return new LifecycleCommand(request.getOperationId(), request.hasAmountMinor() ? request.getAmountMinor() : null);
    }

    private static TransactionResponse transactionResponse(LifecycleTransaction transaction) {
        return TransactionResponse.newBuilder()
                .setOperationId(transaction.operationId())
                .setAuthorizationId(transaction.authorizationId())
                .setType(transaction.type().name())
                .setAmountMinor(transaction.amountMinor())
                .setPostedBalanceMinor(transaction.postedBalanceMinor())
                .setReservedAmountMinor(transaction.reservedAmountMinor())
                .setAvailableBalanceMinor(transaction.availableBalanceMinor())
                .setTimestamp(Timestamp.newBuilder().setSeconds(transaction.timestamp().getEpochSecond())
                        .setNanos(transaction.timestamp().getNano()))
                .build();
    }

    private static Instant instant(Timestamp timestamp) {
        if (timestamp.getNanos() < 0 || timestamp.getNanos() > 999_999_999
                || timestamp.getSeconds() < -62_135_596_800L || timestamp.getSeconds() > 253_402_300_799L) {
            throw DomainException.invalid("timestamp is outside the protobuf Timestamp range.");
        }
        return Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanos());
    }

    private static <T> void respond(StreamObserver<T> observer, Supplier<T> action) {
        T response;
        try {
            response = action.get();
        } catch (DomainException exception) {
            Status status = switch (exception.kind()) {
                case INVALID -> Status.INVALID_ARGUMENT;
                case NOT_FOUND -> Status.NOT_FOUND;
                case CONFLICT -> Status.ALREADY_EXISTS;
                case UNAVAILABLE -> Status.UNAVAILABLE;
            };
            observer.onError(status.withDescription(exception.code() + ": " + exception.getMessage())
                    .asRuntimeException());
            return;
        } catch (RuntimeException exception) {
            LOG.error("gRPC financial operation failed", exception);
            observer.onError(Status.INTERNAL.withDescription("The operation could not be completed.").asRuntimeException());
            return;
        }
        observer.onNext(response);
        observer.onCompleted();
    }
}
