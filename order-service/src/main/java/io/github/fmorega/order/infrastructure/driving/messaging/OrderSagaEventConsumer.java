package io.github.fmorega.order.infrastructure.driving.messaging;

import io.github.fmorega.order.application.model.InventoryResultEvent;
import io.github.fmorega.order.application.ports.driving.ProcessInventoryResultServicePort;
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

  @KafkaListener(topics = "order-saga.events", groupId = "order-service")
  public void consume(ConsumerRecord<String, String> record) {
    Envelope envelope = jsonMapper.readValue(record.value(), Envelope.class);

    validate(envelope, record.key());

    log.info("Saga event received: messageId={}, type={}, partition={}, offset={}",
      envelope.messageId(), envelope.messageType(), record.partition(), record.offset());

    InventoryResultEvent event = new InventoryResultEvent(
      envelope.messageId(), envelope.messageType(), envelope.payload().orderId(),
      envelope.sagaId(), envelope.correlationId(), envelope.causationId(),
      envelope.payload().reason());

    processInventoryResultServicePort.process(event);
  }

  private void validate(Envelope envelope, String key) {
    if (envelope.version() != 1) {
      throw new IllegalArgumentException("Unsupported event version");
    }

    if (!"InventoryReserved".equals(envelope.messageType())
      && !"InventoryReservationRejected".equals(envelope.messageType())) {
      throw new IllegalArgumentException("Unsupported saga event: " + envelope.messageType());
    }

    Payload payload = Objects.requireNonNull(envelope.payload());

    if (envelope.messageId() == null || envelope.sagaId() == null
      || envelope.causationId() == null || envelope.correlationId() == null
      || payload.orderId() == null
      || !Objects.equals(envelope.aggregateId(), payload.orderId())
      || !Objects.equals(envelope.sagaId(), payload.sagaId())
      || !Objects.equals(key, payload.orderId().toString())) {
      throw new IllegalArgumentException("Inconsistent saga event");
    }

    if ("InventoryReservationRejected".equals(envelope.messageType())
      && (payload.reason() == null || payload.reason().isBlank())) {
      throw new IllegalArgumentException("Missing rejection reason");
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

  public record Payload(UUID orderId, UUID sagaId, String reason) {
  }
}
