package io.github.fmorega.inventory.infrastructure.driving.messaging;

import io.github.fmorega.inventory.application.model.ReserveInventoryCommand;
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

  @KafkaListener(topics = "inventory.commands", groupId = "inventory-service")
  public void consume(ConsumerRecord<String, String> record) {
    Envelope envelope = jsonMapper.readValue(record.value(), Envelope.class);

    if (!"ReserveInventory".equals(envelope.messageType()) || envelope.version() != 1) {
      throw new IllegalArgumentException("Unsupported inventory command");
    }

    Payload payload = Objects.requireNonNull(envelope.payload());

    if (payload.orderId() == null
      || !Objects.equals(envelope.aggregateId(), payload.orderId())
      || !Objects.equals(envelope.sagaId(), payload.sagaId())
      || !Objects.equals(record.key(), payload.orderId().toString())) {
      throw new IllegalArgumentException("Inconsistent inventory command");
    }

    log.info("Inventory command received: messageId={}, partition={}, offset={}",
      envelope.messageId(), record.partition(), record.offset());

    var command = new ReserveInventoryCommand(
      envelope.messageId(), payload.orderId(), envelope.sagaId(),
      envelope.correlationId(), payload.lines());

    reserveInventoryServicePort.reserveInventory(command);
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
