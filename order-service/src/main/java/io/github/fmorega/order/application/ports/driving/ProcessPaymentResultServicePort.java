package io.github.fmorega.order.application.ports.driving;

import io.github.fmorega.order.application.model.PaymentResultEvent;

public interface ProcessPaymentResultServicePort {

  void process(PaymentResultEvent event);
}
