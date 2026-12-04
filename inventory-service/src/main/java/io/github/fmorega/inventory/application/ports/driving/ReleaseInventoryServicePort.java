package io.github.fmorega.inventory.application.ports.driving;

import io.github.fmorega.inventory.application.model.ReleaseInventoryCommand;

public interface ReleaseInventoryServicePort {

  void releaseInventory(ReleaseInventoryCommand command);
}
