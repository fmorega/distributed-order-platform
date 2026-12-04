package io.github.fmorega.order.application.services;

import io.github.fmorega.order.application.model.OutboxMessage;
import io.github.fmorega.order.application.model.PaymentResultEvent;
import io.github.fmorega.order.application.ports.driven.InboxRepositoryPort;
import io.github.fmorega.order.application.ports.driven.OrderRepositoryPort;
import io.github.fmorega.order.application.ports.driven.OrderSagaRepositoryPort;
import io.github.fmorega.order.application.ports.driven.OutboxRepositoryPort;
import io.github.fmorega.order.domain.Order;
import io.github.fmorega.order.domain.OrderLine;
import io.github.fmorega.order.domain.OrderSaga;
import io.github.fmorega.order.domain.OrderSagaStatus;
import io.github.fmorega.order.domain.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProcessPaymentResultUseCaseTest {

  @Mock
  private InboxRepositoryPort inboxRepositoryPort;

  @Mock
  private OrderRepositoryPort orderRepositoryPort;

  @Mock
  private OrderSagaRepositoryPort orderSagaRepositoryPort;

  @Mock
  private OutboxRepositoryPort outboxRepositoryPort;

  @InjectMocks
  private ProcessPaymentResultUseCase useCase;

  private Order order;
  private OrderSaga saga;

  @BeforeEach
  void setUp() {
    Instant now = Instant.now();

    order = Order.create(UUID.randomUUID(), List.of(new OrderLine("SKU-001", 2)),
      new BigDecimal("49.90"), "EUR", "pm_test_success", now);

    saga = OrderSaga.start(order.getId(), now);
    saga.inventoryReserved(now);
  }

  @Test
  void shouldCompleteSagaWhenPaymentIsAuthorized() {
    var event = createEvent("PaymentAuthorized", null);
    prepareProcessing(event);

    useCase.process(event);

    assertEquals(OrderStatus.CONFIRMED, order.getStatus());
    assertEquals(OrderSagaStatus.COMPLETED, saga.getStatus());

    verify(orderRepositoryPort).save(order);
    verify(orderSagaRepositoryPort).save(saga);
    verifyNoInteractions(outboxRepositoryPort);
  }

  @Test
  void shouldStartCompensationWhenPaymentIsRejected() {
    var event = createEvent("PaymentRejected", "Payment declined");
    prepareProcessing(event);

    useCase.process(event);

    assertEquals(OrderStatus.PENDING, order.getStatus());
    assertEquals(OrderSagaStatus.COMPENSATING, saga.getStatus());
    assertEquals("Payment declined", saga.getFailureReason());

    verify(orderSagaRepositoryPort).save(saga);
    verify(orderRepositoryPort, never()).save(any());

    verify(outboxRepositoryPort).save(argThat((OutboxMessage message) ->
      "ReleaseInventory".equals(message.messageType())
        && "inventory.commands".equals(message.destination())
        && order.getId().equals(message.aggregateId())
        && event.messageId().equals(message.causationId())));
  }

  @Test
  void shouldIgnoreDuplicatePaymentEvent() {
    var event = createEvent("PaymentAuthorized", null);

    when(inboxRepositoryPort.register(eq(event.messageId()),
      eq(event.messageType()), any(Instant.class))).thenReturn(false);

    useCase.process(event);

    assertEquals(OrderStatus.PENDING, order.getStatus());
    assertEquals(OrderSagaStatus.WAITING_PAYMENT, saga.getStatus());

    verifyNoInteractions(orderRepositoryPort, orderSagaRepositoryPort, outboxRepositoryPort);
  }

  private void prepareProcessing(PaymentResultEvent event) {
    when(inboxRepositoryPort.register(eq(event.messageId()),
      eq(event.messageType()), any(Instant.class))).thenReturn(true);

    when(orderSagaRepositoryPort.findByIdForUpdate(saga.getId())).thenReturn(Optional.of(saga));
    when(orderRepositoryPort.findById(order.getId())).thenReturn(Optional.of(order));
  }

  private PaymentResultEvent createEvent(String type, String reason) {
    return new PaymentResultEvent(UUID.randomUUID(), type, order.getId(), saga.getId(),
      order.getId(), UUID.randomUUID(), UUID.randomUUID(), reason);
  }
}
