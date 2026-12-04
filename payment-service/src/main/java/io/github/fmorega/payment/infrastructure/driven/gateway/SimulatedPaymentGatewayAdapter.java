package io.github.fmorega.payment.infrastructure.driven.gateway;

import io.github.fmorega.payment.application.ports.driven.PaymentGatewayPort;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class SimulatedPaymentGatewayAdapter implements PaymentGatewayPort {

  @Override
  public Decision authorize(UUID orderId, BigDecimal amount, String currency, String paymentMethodReference) {
    return switch (paymentMethodReference) {
      case "pm_test_success", "pm_test_inventory_ok" -> Decision.approved();
      case "pm_test_rejected" -> Decision.rejected("Payment declined by gateway");
      default -> Decision.rejected("Unknown payment method reference");
    };
  }
}
