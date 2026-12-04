package io.github.fmorega.order.application.services;

import io.github.fmorega.order.application.model.InventoryResultEvent;
import io.github.fmorega.order.application.model.OutboxMessage;
import io.github.fmorega.order.application.ports.driven.InboxRepositoryPort;
import io.github.fmorega.order.application.ports.driven.OrderRepositoryPort;
import io.github.fmorega.order.application.ports.driven.OrderSagaRepositoryPort;
import io.github.fmorega.order.application.ports.driven.OutboxRepositoryPort;
import io.github.fmorega.order.application.ports.driving.ProcessInventoryResultServicePort;
import io.github.fmorega.order.domain.Order;
import io.github.fmorega.order.domain.OrderSaga;
import io.github.fmorega.order.domain.OrderSagaStatus;
import io.github.fmorega.order.domain.OrderStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProcessInventoryResultUseCase implements ProcessInventoryResultServicePort {

  private final InboxRepositoryPort inboxRepositoryPort;
  private final OrderRepositoryPort orderRepositoryPort;
  private final OrderSagaRepositoryPort orderSagaRepositoryPort;
  private final OutboxRepositoryPort outboxRepositoryPort;

  @Override
  @Transactional
  public void process(InventoryResultEvent event) {
    Instant now = Instant.now();

    if (!inboxRepositoryPort.register(event.messageId(), event.messageType(), now)) {
      log.info("Duplicate event ignored: messageId={}", event.messageId());
      return;
    }

    OrderSaga saga = orderSagaRepositoryPort.findByIdForUpdate(event.sagaId())
      .orElseThrow(() -> new IllegalStateException("Saga not found: " + event.sagaId()));

    if (!saga.getOrderId().equals(event.orderId())) {
      throw new IllegalStateException("Order and saga mismatch");
    }

    if (saga.getStatus() != OrderSagaStatus.WAITING_INVENTORY) {
      log.warn("Unexpected inventory event ignored: sagaId={}, status={}, event={}",
        saga.getId(), saga.getStatus(), event.messageType());
      return;
    }

    Order order = orderRepositoryPort.findById(event.orderId())
      .orElseThrow(() -> new IllegalStateException("Order not found: " + event.orderId()));

    if (order.getStatus() != OrderStatus.PENDING) {
      throw new IllegalStateException("Unexpected order status: " + order.getStatus());
    }

    switch (event.messageType()) {
      case "InventoryReserved" -> processReserved(order, saga, event, now);
      case "InventoryReservationRejected" -> processRejected(order, saga, event, now);
      default -> throw new IllegalArgumentException("Unsupported event: " + event.messageType());
    }
  }

  private void processReserved(Order order, OrderSaga saga, InventoryResultEvent event, Instant now) {
    saga.inventoryReserved(now);
    orderSagaRepositoryPort.save(saga);

    outboxRepositoryPort.save(OutboxMessage.authorizePayment(order, saga, event, now));

    log.info("Saga advanced: sagaId={}, orderId={}, status={}",
      saga.getId(), order.getId(), saga.getStatus());
  }

  private void processRejected(Order order, OrderSaga saga, InventoryResultEvent event, Instant now) {
    saga.inventoryRejected(event.reason(), now);
    order.cancel(now);

    orderSagaRepositoryPort.save(saga);
    orderRepositoryPort.save(order);

    log.info("Order cancelled: orderId={}, sagaId={}, reason={}",
      order.getId(), saga.getId(), event.reason());
  }
}
