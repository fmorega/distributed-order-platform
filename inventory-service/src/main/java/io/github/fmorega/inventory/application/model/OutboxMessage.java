package io.github.fmorega.inventory.application.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record OutboxMessage(
  UUID id,
  UUID aggregateId,
  UUID sagaId,
  UUID correlationId,
  UUID causationId,
  String messageType,
  String destination,
  String messageKey,
  int version,
  Map<String, Object> payload,
  Instant createdAt
) {

  public static OutboxMessage inventoryReserved(ReserveInventoryCommand command, Instant now) {
    return createEvent(command, "InventoryReserved", Map.of(
      "orderId", command.orderId().toString(),
      "sagaId", command.sagaId().toString()
    ), now);
  }

  public static OutboxMessage inventoryRejected(ReserveInventoryCommand command, String reason, Instant now) {
    return createEvent(command, "InventoryReservationRejected", Map.of(
      "orderId", command.orderId().toString(),
      "sagaId", command.sagaId().toString(),
      "reason", reason
    ), now);
  }

  private static OutboxMessage createEvent(ReserveInventoryCommand command, String type,
                                           Map<String, Object> payload, Instant now) {
    return new OutboxMessage(UUID.randomUUID(), command.orderId(), command.sagaId(),
      command.correlationId(), command.messageId(), type, "order-saga.events",
      command.orderId().toString(), 1, payload, now);
  }

  public static OutboxMessage inventoryReleased(ReleaseInventoryCommand command, Instant now) {
    Map<String, Object> payload = Map.of(
      "orderId", command.orderId().toString(),
      "sagaId", command.sagaId().toString()
    );

    return new OutboxMessage(UUID.randomUUID(), command.orderId(), command.sagaId(),
      command.correlationId(), command.messageId(), "InventoryReleased",
      "order-saga.events", command.orderId().toString(), 1, payload, now);
  }
}
