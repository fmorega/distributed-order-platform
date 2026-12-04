package io.github.fmorega.inventory.infrastructure.driving.messaging;

import io.github.fmorega.inventory.application.model.ReleaseInventoryCommand;
import io.github.fmorega.inventory.application.model.ReserveInventoryCommand;
import io.github.fmorega.inventory.application.ports.driving.ReleaseInventoryServicePort;
import io.github.fmorega.inventory.application.ports.driving.ReserveInventoryServicePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryCommandConsumer {

  private final JsonMapper jsonMapper;
  private final ReserveInventoryServicePort reserveInventoryServicePort;
  private final ReleaseInventoryServicePort releaseInventoryServicePort;

  @KafkaListener(topics = "inventory.commands", groupId = "inventory-service")
  public void consume(ConsumerRecord<String, String> record) {
    Envelope envelope = jsonMapper.readValue(record.value(), Envelope.class);

    validate(envelope, record.key());

    log.info("Inventory command received: messageId={}, type={}, partition={}, offset={}",
      envelope.messageId(), envelope.messageType(), record.partition(), record.offset());

    switch (envelope.messageType()) {
      case "ReserveInventory" -> processReservation(envelope);
      case "ReleaseInventory" -> processRelease(envelope);
      default -> throw new IllegalArgumentException("Unsupported inventory command");
    }
  }

  private void processReservation(Envelope envelope) {
    var command = new ReserveInventoryCommand(
      envelope.messageId(), envelope.payload().orderId(),
      envelope.sagaId(), envelope.correlationId(),
      envelope.payload().lines());

    reserveInventoryServicePort.reserveInventory(command);
  }

  private void processRelease(Envelope envelope) {
    var command = new ReleaseInventoryCommand(
      envelope.messageId(), envelope.payload().orderId(),
      envelope.sagaId(), envelope.correlationId());

    releaseInventoryServicePort.releaseInventory(command);
  }

  private void validate(Envelope envelope, String key) {
    Objects.requireNonNull(envelope);

    if (envelope.version() != 1 || envelope.messageType() == null) {
      throw new IllegalArgumentException("Unsupported inventory command envelope");
    }

    Payload payload = Objects.requireNonNull(envelope.payload());

    if (envelope.messageId() == null || envelope.sagaId() == null
      || envelope.correlationId() == null || payload.orderId() == null
      || !Objects.equals(envelope.aggregateId(), payload.orderId())
      || !Objects.equals(envelope.sagaId(), payload.sagaId())
      || !Objects.equals(envelope.correlationId(), payload.orderId())
      || !Objects.equals(key, payload.orderId().toString())) {
      throw new IllegalArgumentException("Inconsistent inventory command");
    }

    if ("ReleaseInventory".equals(envelope.messageType()) && envelope.causationId() == null) {
      throw new IllegalArgumentException("Missing release command causation");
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

  public record Payload(
    UUID orderId,
    UUID sagaId,
    List<ReserveInventoryCommand.Line> lines
  ) {
  }
}
