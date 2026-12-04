package io.github.fmorega.order.application.services;

import io.github.fmorega.order.application.ports.driven.SagaReconciliationRepositoryPort;
import io.github.fmorega.order.application.ports.driven.SagaReconciliationRepositoryPort.Action;
import io.github.fmorega.order.application.ports.driven.SagaReconciliationRepositoryPort.Candidate;
import io.github.fmorega.order.application.ports.driving.ReconcileSagasServicePort;
import io.github.fmorega.order.domain.OrderStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReconcileSagasUseCase implements ReconcileSagasServicePort {

  private final SagaReconciliationRepositoryPort reconciliationRepositoryPort;

  @Override
  @Transactional
  public void reconcile(int staleAfterMinutes, int batchSize) {
    if (staleAfterMinutes <= 0 || batchSize <= 0) {
      throw new IllegalArgumentException("Invalid reconciliation configuration");
    }

    Instant now = Instant.now();
    Instant cutoff = now.minus(staleAfterMinutes, ChronoUnit.MINUTES);

    var candidates = reconciliationRepositoryPort.findStaleForUpdate(cutoff, batchSize);

    log.info("Saga reconciliation started: candidates={}, cutoff={}", candidates.size(), cutoff);

    int requeued = 0;
    int pending = 0;
    int review = 0;

    for (Candidate candidate : candidates) {
      switch (reconcileCandidate(candidate, now)) {
        case REQUEUED -> requeued++;
        case PENDING_PUBLICATION -> pending++;
        case REVIEW_REQUIRED -> review++;
      }
    }

    log.info("Saga reconciliation finished: scanned={}, requeued={}, pending={}, reviewRequired={}",
      candidates.size(), requeued, pending, review);
  }

  private Result reconcileCandidate(Candidate candidate, Instant now) {
    if (candidate.orderStatus() != OrderStatus.PENDING) {
      return requireReview(candidate, null, "Unexpected order status: " + candidate.orderStatus(), now);
    }

    String messageType = switch (candidate.sagaStatus()) {
      case WAITING_INVENTORY -> "ReserveInventory";
      case WAITING_PAYMENT -> "AuthorizePayment";
      case COMPENSATING -> "ReleaseInventory";
      default -> throw new IllegalStateException("Unsupported saga status: " + candidate.sagaStatus());
    };

    var commands = reconciliationRepositoryPort.findCommandsForUpdate(candidate, messageType);

    if (commands.size() != 1) {
      return requireReview(candidate, null,
        "Expected one " + messageType + " command, found " + commands.size(), now);
    }

    var command = commands.getFirst();

    if (command.publishedAt() == null) {
      log.info("Command already pending publication: sagaId={}, messageId={}",
        candidate.sagaId(), command.id());

      return Result.PENDING_PUBLICATION;
    }

    if (reconciliationRepositoryPort.wasRequeued(candidate)) {
      return requireReview(candidate, command.id(),
        "Saga remains stale after command replay", now);
    }

    reconciliationRepositoryPort.requeue(command.id());

    reconciliationRepositoryPort.recordAction(candidate, command.id(), Action.REQUEUED,
      "Original " + messageType + " command requeued", now);

    log.info("Saga command requeued: sagaId={}, messageId={}, type={}",
      candidate.sagaId(), command.id(), messageType);

    return Result.REQUEUED;
  }

  private Result requireReview(Candidate candidate, UUID commandId, String reason, Instant now) {
    reconciliationRepositoryPort.recordAction(candidate, commandId, Action.REVIEW_REQUIRED, reason, now);

    log.warn("Saga requires manual review: sagaId={}, orderId={}, reason={}",
      candidate.sagaId(), candidate.orderId(), reason);

    return Result.REVIEW_REQUIRED;
  }

  private enum Result {
    REQUEUED,
    PENDING_PUBLICATION,
    REVIEW_REQUIRED
  }
}
