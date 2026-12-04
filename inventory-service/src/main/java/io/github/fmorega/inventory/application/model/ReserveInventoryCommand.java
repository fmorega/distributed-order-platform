package io.github.fmorega.inventory.application.model;

import java.util.List;
import java.util.UUID;

public record ReserveInventoryCommand(
  UUID messageId,
  UUID orderId,
  UUID sagaId,
  UUID correlationId,
  List<Line> lines
) {

  public record Line(String sku, int quantity) {
  }
}
