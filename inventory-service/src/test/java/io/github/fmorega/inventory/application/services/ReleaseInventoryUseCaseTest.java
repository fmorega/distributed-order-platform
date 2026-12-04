package io.github.fmorega.inventory.application.services;

import io.github.fmorega.inventory.application.model.OutboxMessage;
import io.github.fmorega.inventory.application.model.ReleaseInventoryCommand;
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
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReleaseInventoryUseCaseTest {

  @Mock
  private InboxRepositoryPort inboxRepositoryPort;

  @Mock
  private InventoryRepositoryPort inventoryRepositoryPort;

  @Mock
  private OutboxRepositoryPort outboxRepositoryPort;

  @InjectMocks
  private ReleaseInventoryUseCase useCase;

  private ReleaseInventoryCommand command;

  @BeforeEach
  void setUp() {
    UUID orderId = UUID.randomUUID();

    command = new ReleaseInventoryCommand(UUID.randomUUID(), orderId, UUID.randomUUID(), orderId);
  }

  @Test
  void shouldReleaseInventoryAndPublishResult() {
    when(inboxRepositoryPort.register(eq(command.messageId()),
      eq("ReleaseInventory"), any(Instant.class))).thenReturn(true);

    when(inventoryRepositoryPort.releaseByOrderId(eq(command.orderId()), any(Instant.class)))
      .thenReturn(2);

    useCase.releaseInventory(command);

    verify(inventoryRepositoryPort).releaseByOrderId(eq(command.orderId()), any(Instant.class));

    verify(outboxRepositoryPort).save(argThat((OutboxMessage message) ->
      "InventoryReleased".equals(message.messageType())
        && "order-saga.events".equals(message.destination())
        && command.orderId().equals(message.aggregateId())
        && command.messageId().equals(message.causationId())));
  }

  @Test
  void shouldNotReleaseInventoryTwiceForSameCommand() {
    when(inboxRepositoryPort.register(eq(command.messageId()),
      eq("ReleaseInventory"), any(Instant.class))).thenReturn(false);

    useCase.releaseInventory(command);

    verifyNoInteractions(inventoryRepositoryPort, outboxRepositoryPort);
  }
}
