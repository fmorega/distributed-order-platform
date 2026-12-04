package io.github.fmorega.order.application.ports.driving;

import io.github.fmorega.order.application.model.InventoryResultEvent;

public interface ProcessInventoryResultServicePort {

  void process(InventoryResultEvent event);
}
