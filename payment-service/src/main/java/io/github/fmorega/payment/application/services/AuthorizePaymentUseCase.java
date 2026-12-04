package io.github.fmorega.payment.application.services;

import io.github.fmorega.payment.application.model.AuthorizePaymentCommand;
import io.github.fmorega.payment.application.model.OutboxMessage;
import io.github.fmorega.payment.application.ports.driven.InboxRepositoryPort;
import io.github.fmorega.payment.application.ports.driven.OutboxRepositoryPort;
import io.github.fmorega.payment.application.ports.driven.PaymentGatewayPort;
import io.github.fmorega.payment.application.ports.driven.PaymentRepositoryPort;
import io.github.fmorega.payment.application.ports.driving.AuthorizePaymentServicePort;
import io.github.fmorega.payment.domain.PaymentAuthorization;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthorizePaymentUseCase implements AuthorizePaymentServicePort {

  private final InboxRepositoryPort inboxRepositoryPort;
  private final PaymentRepositoryPort paymentRepositoryPort;
  private final PaymentGatewayPort paymentGatewayPort;
  private final OutboxRepositoryPort outboxRepositoryPort;

  @Override
  @Transactional
  public void authorizePayment(AuthorizePaymentCommand command) {
    Instant now = Instant.now();

    if (!inboxRepositoryPort.register(command.messageId(), "AuthorizePayment", now)) {
      log.info("Duplicate payment command ignored: messageId={}", command.messageId());
      return;
    }

    var existingPayment = paymentRepositoryPort.findByOrderId(command.orderId());

    if (existingPayment.isPresent()) {
      validateExistingPayment(existingPayment.get(), command);
      log.info("Payment already processed: orderId={}", command.orderId());
      return;
    }

    var decision = paymentGatewayPort.authorize(command.orderId(), command.totalAmount(),
      command.currency(), command.paymentMethodReference());

    var status = decision.authorized()
      ? PaymentAuthorization.Status.AUTHORIZED
      : PaymentAuthorization.Status.REJECTED;

    var payment = new PaymentAuthorization(UUID.randomUUID(), command.orderId(), command.sagaId(),
      command.totalAmount(), command.currency(), command.paymentMethodReference(),
      status, decision.reason(), now);

    if (!paymentRepositoryPort.insert(payment)) {
      var persistedPayment = paymentRepositoryPort.findByOrderId(command.orderId()).orElseThrow();

      validateExistingPayment(persistedPayment, command);

      log.info("Concurrent payment already processed: orderId={}", command.orderId());
      return;
    }

    outboxRepositoryPort.save(OutboxMessage.paymentResult(command, payment, now));

    log.info("Payment processed: paymentId={}, orderId={}, status={}, reason={}",
      payment.id(), payment.orderId(), payment.status(), payment.failureReason());
  }

  private void validateExistingPayment(PaymentAuthorization payment, AuthorizePaymentCommand command) {
    if (!payment.sagaId().equals(command.sagaId())
      || payment.totalAmount().compareTo(command.totalAmount()) != 0
      || !payment.currency().equals(command.currency())
      || !payment.paymentMethodReference().equals(command.paymentMethodReference())) {
      throw new IllegalStateException("Conflicting payment command for order: " + command.orderId());
    }
  }
}
