package io.github.fmorega.order.application.services;

import io.github.fmorega.order.application.ports.driven.SagaReconciliationRepositoryPort;
import io.github.fmorega.order.application.ports.driven.SagaReconciliationRepositoryPort.Action;
import io.github.fmorega.order.application.ports.driven.SagaReconciliationRepositoryPort.Candidate;
import io.github.fmorega.order.application.ports.driven.SagaReconciliationRepositoryPort.Command;
import io.github.fmorega.order.domain.OrderSagaStatus;
import io.github.fmorega.order.domain.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReconcileSagasUseCaseTest {

  @Mock
  private SagaReconciliationRepositoryPort reconciliationRepositoryPort;

  @InjectMocks
  private ReconcileSagasUseCase useCase;

  private Candidate candidate;
  private UUID messageId;

  @BeforeEach
  void setUp() {
    candidate = new Candidate(UUID.randomUUID(), UUID.randomUUID(),
      OrderSagaStatus.WAITING_INVENTORY, OrderStatus.PENDING);

    messageId = UUID.randomUUID();

    when(reconciliationRepositoryPort.findStaleForUpdate(any(Instant.class), eq(100)))
      .thenReturn(List.of(candidate));
  }

  @Test
  void shouldRequeueOriginalCommand() {
    var command = new Command(messageId, Instant.now().minusSeconds(3600));

    when(reconciliationRepositoryPort.findCommandsForUpdate(candidate, "ReserveInventory"))
      .thenReturn(List.of(command));

    when(reconciliationRepositoryPort.wasRequeued(candidate)).thenReturn(false);

    useCase.reconcile(5, 100);

    verify(reconciliationRepositoryPort).requeue(messageId);

    verify(reconciliationRepositoryPort).recordAction(eq(candidate), eq(messageId),
      eq(Action.REQUEUED), anyString(), any(Instant.class));
  }

  @Test
  void shouldNotRequeueCommandAlreadyPendingPublication() {
    var command = new Command(messageId, null);

    when(reconciliationRepositoryPort.findCommandsForUpdate(candidate, "ReserveInventory"))
      .thenReturn(List.of(command));

    useCase.reconcile(5, 100);

    verify(reconciliationRepositoryPort, never()).requeue(any());
    verify(reconciliationRepositoryPort, never()).recordAction(
      any(), any(), any(), anyString(), any());
  }

  @Test
  void shouldRequireManualReviewWhenReplayDidNotResolveSaga() {
    var command = new Command(messageId, Instant.now().minusSeconds(3600));

    when(reconciliationRepositoryPort.findCommandsForUpdate(candidate, "ReserveInventory"))
      .thenReturn(List.of(command));

    when(reconciliationRepositoryPort.wasRequeued(candidate)).thenReturn(true);

    useCase.reconcile(5, 100);

    verify(reconciliationRepositoryPort, never()).requeue(any());

    verify(reconciliationRepositoryPort).recordAction(eq(candidate), eq(messageId),
      eq(Action.REVIEW_REQUIRED), anyString(), any(Instant.class));
  }
}
