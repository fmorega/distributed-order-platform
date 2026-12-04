package io.github.fmorega.order.application.services;

import io.github.fmorega.order.application.model.OutboxMessage;
import io.github.fmorega.order.application.model.PaymentResultEvent;
import io.github.fmorega.order.application.ports.driven.InboxRepositoryPort;
import io.github.fmorega.order.application.ports.driven.OrderRepositoryPort;
import io.github.fmorega.order.application.ports.driven.OrderSagaRepositoryPort;
import io.github.fmorega.order.application.ports.driven.OutboxRepositoryPort;
import io.github.fmorega.order.application.ports.driving.ProcessPaymentResultServicePort;
import io.github.fmorega.order.domain.Order;
import io.github.fmorega.order.domain.OrderSaga;
import io.github.fmorega.order.domain.OrderSagaStatus;
import io.github.fmorega.order.domain.OrderStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProcessPaymentResultUseCase implements ProcessPaymentResultServicePort {

  private final InboxRepositoryPort inboxRepositoryPort;
  private final OrderRepositoryPort orderRepositoryPort;
  private final OrderSagaRepositoryPort orderSagaRepositoryPort;
  private final OutboxRepositoryPort outboxRepositoryPort;

  @Override
  @Transactional
  public void process(PaymentResultEvent event) {
    Instant now = Instant.now();

    if (!"PaymentAuthorized".equals(event.messageType())
      && !"PaymentRejected".equals(event.messageType())) {
      throw new IllegalArgumentException("Unsupported payment event: " + event.messageType());
    }

    if (!inboxRepositoryPort.register(event.messageId(), event.messageType(), now)) {
      log.info("Duplicate payment event ignored: messageId={}", event.messageId());
      return;
    }

    OrderSaga saga = orderSagaRepositoryPort.findByIdForUpdate(event.sagaId())
      .orElseThrow(() -> new IllegalStateException("Saga not found: " + event.sagaId()));

    if (!saga.getOrderId().equals(event.orderId())) {
      throw new IllegalStateException("Order and saga mismatch");
    }

    Order order = orderRepositoryPort.findById(event.orderId())
      .orElseThrow(() -> new IllegalStateException("Order not found: " + event.orderId()));

    if (alreadyProcessed(event, saga, order)) {
      log.info("Payment result already processed: sagaId={}, orderId={}",
        saga.getId(), order.getId());
      return;
    }

    if (saga.getStatus() != OrderSagaStatus.WAITING_PAYMENT) {
      throw new IllegalStateException("Unexpected saga status: " + saga.getStatus());
    }

    if (order.getStatus() != OrderStatus.PENDING) {
      throw new IllegalStateException("Unexpected order status: " + order.getStatus());
    }

    switch (event.messageType()) {
      case "PaymentAuthorized" -> processAuthorized(event, saga, order, now);
      case "PaymentRejected" -> processRejected(event, saga, now);
      default -> throw new IllegalArgumentException("Unsupported payment event");
    }
  }

  private void processAuthorized(PaymentResultEvent event, OrderSaga saga, Order order, Instant now) {
    saga.paymentAuthorized(now);
    order.confirm(now);

    orderSagaRepositoryPort.save(saga);
    orderRepositoryPort.save(order);

    log.info("Saga completed: sagaId={}, orderId={}, paymentId={}",
      saga.getId(), order.getId(), event.paymentId());
  }

  private void processRejected(PaymentResultEvent event, OrderSaga saga, Instant now) {
    if (event.reason() == null || event.reason().isBlank()) {
      throw new IllegalArgumentException("Missing payment rejection reason");
    }

    saga.paymentRejected(event.reason(), now);
    orderSagaRepositoryPort.save(saga);

    outboxRepositoryPort.save(OutboxMessage.releaseInventory(saga, event, now));

    log.info("Saga compensation started: sagaId={}, orderId={}, reason={}",
      saga.getId(), saga.getOrderId(), event.reason());
  }

  private boolean alreadyProcessed(PaymentResultEvent event, OrderSaga saga, Order order) {
    if ("PaymentAuthorized".equals(event.messageType())) {
      return saga.getStatus() == OrderSagaStatus.COMPLETED
        && order.getStatus() == OrderStatus.CONFIRMED;
    }

    if (!Objects.equals(saga.getFailureReason(), event.reason())) {
      return false;
    }

    return (saga.getStatus() == OrderSagaStatus.COMPENSATING
      && order.getStatus() == OrderStatus.PENDING)
      || (saga.getStatus() == OrderSagaStatus.CANCELLED
      && order.getStatus() == OrderStatus.CANCELLED);
  }
}
