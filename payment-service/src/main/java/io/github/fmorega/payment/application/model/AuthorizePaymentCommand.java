package io.github.fmorega.payment.application.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.UUID;

public record AuthorizePaymentCommand(
  UUID messageId,
  UUID orderId,
  UUID sagaId,
  UUID correlationId,
  BigDecimal totalAmount,
  String currency,
  String paymentMethodReference
) {

  public AuthorizePaymentCommand {
    Objects.requireNonNull(messageId);
    Objects.requireNonNull(orderId);
    Objects.requireNonNull(sagaId);
    Objects.requireNonNull(correlationId);

    if (totalAmount == null || totalAmount.signum() <= 0) {
      throw new IllegalArgumentException("Invalid payment amount");
    }

    totalAmount = totalAmount.setScale(2, RoundingMode.UNNECESSARY);

    if (totalAmount.precision() > 19) {
      throw new IllegalArgumentException("Payment amount exceeds maximum precision");
    }

    if (currency == null || !currency.matches("[A-Z]{3}")) {
      throw new IllegalArgumentException("Invalid currency");
    }

    if (paymentMethodReference == null || paymentMethodReference.isBlank()) {
      throw new IllegalArgumentException("Invalid payment method reference");
    }
  }
}
