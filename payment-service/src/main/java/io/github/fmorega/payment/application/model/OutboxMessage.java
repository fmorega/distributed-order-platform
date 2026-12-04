package io.github.fmorega.payment.application.model;

import io.github.fmorega.payment.domain.PaymentAuthorization;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record OutboxMessage(
  UUID id,
  UUID aggregateId,
  UUID sagaId,
  UUID correlationId,
  UUID causationId,
  String messageType,
  String destination,
  String messageKey,
  int version,
  Map<String, Object> payload,
  Instant createdAt
) {

  public static OutboxMessage paymentResult(AuthorizePaymentCommand command,
                                            PaymentAuthorization payment, Instant now) {
    boolean authorized = payment.status() == PaymentAuthorization.Status.AUTHORIZED;

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("orderId", command.orderId().toString());
    payload.put("sagaId", command.sagaId().toString());
    payload.put("paymentId", payment.id().toString());

    if (!authorized) {
      payload.put("reason", payment.failureReason());
    }

    String type = authorized ? "PaymentAuthorized" : "PaymentRejected";

    return new OutboxMessage(UUID.randomUUID(), command.orderId(), command.sagaId(),
      command.correlationId(), command.messageId(), type, "order-saga.events",
      command.orderId().toString(), 1, payload, now);
  }
}
