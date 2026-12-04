package io.github.fmorega.payment.application.ports.driving;

import io.github.fmorega.payment.application.model.AuthorizePaymentCommand;

public interface AuthorizePaymentServicePort {

  void authorizePayment(AuthorizePaymentCommand command);
}
