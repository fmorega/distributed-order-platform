package io.github.fmorega.inventory.application.ports.driven;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface InventoryRepositoryPort {

  Optional<Integer> findAvailableForUpdate(String sku);

  void reserve(UUID orderId, String sku, int quantity, Instant now);

  int releaseByOrderId(UUID orderId, Instant now);
}
