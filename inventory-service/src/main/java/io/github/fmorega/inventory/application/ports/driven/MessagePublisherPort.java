package io.github.fmorega.inventory.application.ports.driven;

import io.github.fmorega.inventory.application.model.OutboxMessage;

public interface MessagePublisherPort {

  void publish(OutboxMessage message);
}
