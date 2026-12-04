package io.github.fmorega.inventory.application.ports.driving;

import io.github.fmorega.inventory.application.model.ReserveInventoryCommand;

public interface ReserveInventoryServicePort {

  void reserveInventory(ReserveInventoryCommand command);
}
