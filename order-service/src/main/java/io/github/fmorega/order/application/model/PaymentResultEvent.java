package io.github.fmorega.order.application.model;

import java.util.UUID;

public record PaymentResultEvent(
  UUID messageId,
  String messageType,
  UUID orderId,
  UUID sagaId,
  UUID correlationId,
  UUID causationId,
  UUID paymentId,
  String reason
) {
}
