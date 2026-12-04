package io.github.fmorega.order.application.ports.driven;

import io.github.fmorega.order.domain.OrderSagaStatus;
import io.github.fmorega.order.domain.OrderStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SagaReconciliationRepositoryPort {

  List<Candidate> findStaleForUpdate(Instant cutoff, int limit);

  List<Command> findCommandsForUpdate(Candidate candidate, String messageType);

  boolean wasRequeued(Candidate candidate);

  void requeue(UUID messageId);

  void recordAction(Candidate candidate, UUID commandId, Action action, String reason, Instant now);

  record Candidate(UUID sagaId, UUID orderId, OrderSagaStatus sagaStatus, OrderStatus orderStatus) {
  }

  record Command(UUID id, Instant publishedAt) {
  }

  enum Action {
    REQUEUED,
    REVIEW_REQUIRED
  }
}
