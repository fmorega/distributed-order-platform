package io.github.fmorega.inventory.application.services;

import io.github.fmorega.inventory.application.model.OutboxMessage;
import io.github.fmorega.inventory.application.model.ReserveInventoryCommand;
import io.github.fmorega.inventory.application.ports.driven.InboxRepositoryPort;
import io.github.fmorega.inventory.application.ports.driven.InventoryRepositoryPort;
import io.github.fmorega.inventory.application.ports.driven.OutboxRepositoryPort;
import io.github.fmorega.inventory.application.ports.driving.ReserveInventoryServicePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReserveInventoryUseCase implements ReserveInventoryServicePort {

  private final InboxRepositoryPort inboxRepositoryPort;
  private final InventoryRepositoryPort inventoryRepositoryPort;
  private final OutboxRepositoryPort outboxRepositoryPort;

  @Override
  @Transactional
  public void reserveInventory(ReserveInventoryCommand command) {
    Instant now = Instant.now();

    Objects.requireNonNull(command.messageId());
    Objects.requireNonNull(command.orderId());
    Objects.requireNonNull(command.sagaId());
    Objects.requireNonNull(command.correlationId());

    if (!inboxRepositoryPort.register(command.messageId(), "ReserveInventory", now)) {
      log.info("Duplicate command ignored: messageId={}", command.messageId());
      return;
    }

    Map<String, Integer> requestedStock = aggregateLines(command);

    for (var entry : requestedStock.entrySet()) {
      String sku = entry.getKey();
      int requested = entry.getValue();

      int available = inventoryRepositoryPort.findAvailableForUpdate(sku).orElse(0);

      if (available < requested) {
        String reason = "Insufficient stock for " + sku
          + ": requested=" + requested + ", available=" + available;

        outboxRepositoryPort.save(OutboxMessage.inventoryRejected(command, reason, now));

        log.info("Inventory rejected: orderId={}, reason={}", command.orderId(), reason);
        return;
      }
    }

    for (var entry : requestedStock.entrySet()) {
      inventoryRepositoryPort.reserve(command.orderId(), entry.getKey(), entry.getValue(), now);
    }

    outboxRepositoryPort.save(OutboxMessage.inventoryReserved(command, now));

    log.info("Inventory reserved: orderId={}, stock={}", command.orderId(), requestedStock);
  }

  private Map<String, Integer> aggregateLines(ReserveInventoryCommand command) {
    if (command.lines() == null || command.lines().isEmpty()) {
      throw new IllegalArgumentException("Order lines cannot be empty");
    }

    Map<String, Integer> stock = new TreeMap<>();

    for (var line : command.lines()) {
      if (line == null || line.sku() == null || line.sku().isBlank() || line.quantity() <= 0) {
        throw new IllegalArgumentException("Invalid inventory line");
      }

      stock.merge(line.sku(), line.quantity(), Math::addExact);
    }

    return stock;
  }
}
