package io.github.fmorega.inventory.application.services;

import io.github.fmorega.inventory.application.model.OutboxMessage;
import io.github.fmorega.inventory.application.model.ReleaseInventoryCommand;
import io.github.fmorega.inventory.application.ports.driven.InboxRepositoryPort;
import io.github.fmorega.inventory.application.ports.driven.InventoryRepositoryPort;
import io.github.fmorega.inventory.application.ports.driven.OutboxRepositoryPort;
import io.github.fmorega.inventory.application.ports.driving.ReleaseInventoryServicePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReleaseInventoryUseCase implements ReleaseInventoryServicePort {

  private final InboxRepositoryPort inboxRepositoryPort;
  private final InventoryRepositoryPort inventoryRepositoryPort;
  private final OutboxRepositoryPort outboxRepositoryPort;

  @Override
  @Transactional
  public void releaseInventory(ReleaseInventoryCommand command) {
    Instant now = Instant.now();

    Objects.requireNonNull(command.messageId());
    Objects.requireNonNull(command.orderId());
    Objects.requireNonNull(command.sagaId());
    Objects.requireNonNull(command.correlationId());

    if (!inboxRepositoryPort.register(command.messageId(), "ReleaseInventory", now)) {
      log.info("Duplicate release command ignored: messageId={}", command.messageId());
      return;
    }

    int released = inventoryRepositoryPort.releaseByOrderId(command.orderId(), now);

    outboxRepositoryPort.save(OutboxMessage.inventoryReleased(command, now));

    log.info("Inventory released: orderId={}, releasedReservations={}",
      command.orderId(), released);
  }
}
