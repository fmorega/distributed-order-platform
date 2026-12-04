package io.github.fmorega.order.application.model;

import java.util.UUID;

public record InventoryResultEvent(
  UUID messageId,
  String messageType,
  UUID orderId,
  UUID sagaId,
  UUID correlationId,
  UUID causationId,
  String reason
) {
}
