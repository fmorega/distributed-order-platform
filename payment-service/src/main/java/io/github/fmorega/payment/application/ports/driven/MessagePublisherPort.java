package io.github.fmorega.payment.application.ports.driven;

import io.github.fmorega.payment.application.model.OutboxMessage;

public interface MessagePublisherPort {

  void publish(OutboxMessage message);
}
