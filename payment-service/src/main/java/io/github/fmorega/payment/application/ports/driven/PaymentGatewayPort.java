package io.github.fmorega.payment.application.ports.driven;

import java.math.BigDecimal;
import java.util.UUID;

public interface PaymentGatewayPort {

  Decision authorize(UUID orderId, BigDecimal amount, String currency, String paymentMethodReference);

  record Decision(boolean authorized, String reason) {

    public static Decision approved() {
      return new Decision(true, null);
    }

    public static Decision rejected(String reason) {
      return new Decision(false, reason);
    }
  }
}
