package io.github.fmorega.inventory.application.services;

import io.github.fmorega.inventory.application.model.OutboxMessage;
import io.github.fmorega.inventory.application.model.ReserveInventoryCommand;
import io.github.fmorega.inventory.application.ports.driven.InboxRepositoryPort;
import io.github.fmorega.inventory.application.ports.driven.InventoryRepositoryPort;
import io.github.fmorega.inventory.application.ports.driven.OutboxRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReserveInventoryUseCaseTest {

  @Mock
  private InboxRepositoryPort inboxRepositoryPort;

  @Mock
  private InventoryRepositoryPort inventoryRepositoryPort;

  @Mock
  private OutboxRepositoryPort outboxRepositoryPort;

  @InjectMocks
  private ReserveInventoryUseCase useCase;

  private ReserveInventoryCommand command;

  @BeforeEach
  void setUp() {
    UUID orderId = UUID.randomUUID();

    command = new ReserveInventoryCommand(UUID.randomUUID(), orderId, UUID.randomUUID(), orderId,
      List.of(
        new ReserveInventoryCommand.Line("SKU-001", 2),
        new ReserveInventoryCommand.Line("SKU-002", 1)
      ));
  }

  @Test
  void shouldReserveInventoryWhenAllProductsAreAvailable() {
    registerCommand(true);

    when(inventoryRepositoryPort.findAvailableForUpdate("SKU-001")).thenReturn(Optional.of(10));
    when(inventoryRepositoryPort.findAvailableForUpdate("SKU-002")).thenReturn(Optional.of(5));

    useCase.reserveInventory(command);

    verify(inventoryRepositoryPort).reserve(eq(command.orderId()), eq("SKU-001"), eq(2), any(Instant.class));
    verify(inventoryRepositoryPort).reserve(eq(command.orderId()), eq("SKU-002"), eq(1), any(Instant.class));

    verify(outboxRepositoryPort).save(argThat((OutboxMessage message) ->
      "InventoryReserved".equals(message.messageType())
        && command.orderId().equals(message.aggregateId())
        && command.messageId().equals(message.causationId())));
  }

  @Test
  void shouldRejectEntireReservationWhenOneProductHasInsufficientStock() {
    registerCommand(true);

    when(inventoryRepositoryPort.findAvailableForUpdate("SKU-001")).thenReturn(Optional.of(10));
    when(inventoryRepositoryPort.findAvailableForUpdate("SKU-002")).thenReturn(Optional.of(0));

    useCase.reserveInventory(command);

    verify(inventoryRepositoryPort, never()).reserve(any(), anyString(), anyInt(), any(Instant.class));

    verify(outboxRepositoryPort).save(argThat((OutboxMessage message) ->
      "InventoryReservationRejected".equals(message.messageType())
        && command.orderId().equals(message.aggregateId())
        && message.payload().get("reason").toString().contains("SKU-002")));
  }

  @Test
  void shouldIgnoreDuplicateReservationCommand() {
    registerCommand(false);

    useCase.reserveInventory(command);

    verifyNoInteractions(inventoryRepositoryPort, outboxRepositoryPort);
  }

  private void registerCommand(boolean registered) {
    when(inboxRepositoryPort.register(eq(command.messageId()),
      eq("ReserveInventory"), any(Instant.class))).thenReturn(registered);
  }
}
