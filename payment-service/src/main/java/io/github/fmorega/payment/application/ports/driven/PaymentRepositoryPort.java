package io.github.fmorega.payment.application.ports.driven;

import io.github.fmorega.payment.domain.PaymentAuthorization;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepositoryPort {

  Optional<PaymentAuthorization> findByOrderId(UUID orderId);

  boolean insert(PaymentAuthorization payment);
}
