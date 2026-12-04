package io.github.fmorega.order.infrastructure.driving.messaging;

import io.github.fmorega.order.application.model.InventoryResultEvent;
import io.github.fmorega.order.application.model.PaymentResultEvent;
import io.github.fmorega.order.application.ports.driving.ProcessInventoryResultServicePort;
import io.github.fmorega.order.application.ports.driving.ProcessPaymentResultServicePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.Objects;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderSagaEventConsumer {

  private final JsonMapper jsonMapper;
  private final ProcessInventoryResultServicePort processInventoryResultServicePort;
  private final ProcessPaymentResultServicePort processPaymentResultServicePort;

  @KafkaListener(topics = "order-saga.events", groupId = "order-service")
  public void consume(ConsumerRecord<String, String> record) {
    Envelope envelope = jsonMapper.readValue(record.value(), Envelope.class);

    validate(envelope, record.key());

    log.info("Saga event received: messageId={}, type={}, partition={}, offset={}",
      envelope.messageId(), envelope.messageType(), record.partition(), record.offset());

    switch (envelope.messageType()) {
      case "InventoryReserved", "InventoryReservationRejected", "InventoryReleased" ->
        processInventoryResult(envelope);
      case "PaymentAuthorized", "PaymentRejected" ->
        processPaymentResult(envelope);
      default -> throw new IllegalArgumentException("Unsupported saga event: " + envelope.messageType());
    }
  }

  private void processInventoryResult(Envelope envelope) {
    var event = new InventoryResultEvent(
      envelope.messageId(), envelope.messageType(), envelope.payload().orderId(),
      envelope.sagaId(), envelope.correlationId(), envelope.causationId(),
      envelope.payload().reason());

    processInventoryResultServicePort.process(event);
  }

  private void processPaymentResult(Envelope envelope) {
    var event = new PaymentResultEvent(
      envelope.messageId(), envelope.messageType(), envelope.payload().orderId(),
      envelope.sagaId(), envelope.correlationId(), envelope.causationId(),
      envelope.payload().paymentId(), envelope.payload().reason());

    processPaymentResultServicePort.process(event);
  }

  private void validate(Envelope envelope, String key) {
    Objects.requireNonNull(envelope);

    if (envelope.version() != 1 || envelope.messageType() == null) {
      throw new IllegalArgumentException("Unsupported saga event envelope");
    }

    Payload payload = Objects.requireNonNull(envelope.payload());

    if (envelope.messageId() == null || envelope.sagaId() == null
      || envelope.causationId() == null || envelope.correlationId() == null
      || payload.orderId() == null
      || !Objects.equals(envelope.aggregateId(), payload.orderId())
      || !Objects.equals(envelope.sagaId(), payload.sagaId())
      || !Objects.equals(envelope.correlationId(), payload.orderId())
      || !Objects.equals(key, payload.orderId().toString())) {
      throw new IllegalArgumentException("Inconsistent saga event");
    }

    if (("InventoryReservationRejected".equals(envelope.messageType())
      || "PaymentRejected".equals(envelope.messageType()))
      && (payload.reason() == null || payload.reason().isBlank())) {
      throw new IllegalArgumentException("Missing rejection reason");
    }

    if (("PaymentAuthorized".equals(envelope.messageType())
      || "PaymentRejected".equals(envelope.messageType()))
      && payload.paymentId() == null) {
      throw new IllegalArgumentException("Missing payment identifier");
    }
  }

  public record Envelope(
    UUID messageId,
    String messageType,
    UUID aggregateId,
    UUID sagaId,
    UUID correlationId,
    UUID causationId,
    int version,
    String occurredAt,
    Payload payload
  ) {
  }

  public record Payload(UUID orderId, UUID sagaId, UUID paymentId, String reason) {
  }
}
