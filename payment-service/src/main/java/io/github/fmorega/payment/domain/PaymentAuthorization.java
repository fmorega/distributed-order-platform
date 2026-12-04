package io.github.fmorega.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentAuthorization(
  UUID id,
  UUID orderId,
  UUID sagaId,
  BigDecimal totalAmount,
  String currency,
  String paymentMethodReference,
  Status status,
  String failureReason,
  Instant createdAt
) {

  public enum Status {
    AUTHORIZED,
    REJECTED
  }
}
