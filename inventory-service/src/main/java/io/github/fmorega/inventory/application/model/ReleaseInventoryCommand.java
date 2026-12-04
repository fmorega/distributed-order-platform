package io.github.fmorega.inventory.application.model;

import java.util.UUID;

public record ReleaseInventoryCommand(
  UUID messageId,
  UUID orderId,
  UUID sagaId,
  UUID correlationId
) {
}
