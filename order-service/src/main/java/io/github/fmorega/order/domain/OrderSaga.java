package io.github.fmorega.order.domain;

import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
public class OrderSaga {

  private final UUID id;
  private final UUID orderId;
  private OrderSagaStatus status;
  private String failureReason;
  private final Instant createdAt;
  private Instant updatedAt;

  private OrderSaga(UUID id, UUID orderId, OrderSagaStatus status, String failureReason, Instant createdAt, Instant updatedAt) {
    this.id = id;
    this.orderId = orderId;
    this.status = status;
    this.failureReason = failureReason;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  public static OrderSaga start(UUID orderId, Instant now) {
    return new OrderSaga(UUID.randomUUID(), orderId, OrderSagaStatus.WAITING_INVENTORY, null, now, now);
  }

  public static OrderSaga restore(UUID id, UUID orderId, OrderSagaStatus status, String failureReason,
                                  Instant createdAt, Instant updatedAt) {
    return new OrderSaga(id, orderId, status, failureReason, createdAt, updatedAt);
  }

  public void inventoryReserved(Instant now) {
    requireStatus(OrderSagaStatus.WAITING_INVENTORY);

    this.status = OrderSagaStatus.WAITING_PAYMENT;
    this.updatedAt = now;
  }

  public void inventoryRejected(String reason, Instant now) {
    requireStatus(OrderSagaStatus.WAITING_INVENTORY);

    this.status = OrderSagaStatus.CANCELLED;
    this.failureReason = reason;
    this.updatedAt = now;
  }

  private void requireStatus(OrderSagaStatus expected) {
    if (this.status != expected) {
      throw new IllegalStateException("Invalid saga transition: expected "
        + expected + ", current=" + this.status);
    }
  }

  public void paymentAuthorized(Instant now) {
    requireStatus(OrderSagaStatus.WAITING_PAYMENT);

    this.status = OrderSagaStatus.COMPLETED;
    this.updatedAt = now;
  }

  public void paymentRejected(String reason, Instant now) {
    requireStatus(OrderSagaStatus.WAITING_PAYMENT);

    this.status = OrderSagaStatus.COMPENSATING;
    this.failureReason = reason;
    this.updatedAt = now;
  }

  public void inventoryReleased(Instant now) {
    requireStatus(OrderSagaStatus.COMPENSATING);

    this.status = OrderSagaStatus.CANCELLED;
    this.updatedAt = now;
  }
}
