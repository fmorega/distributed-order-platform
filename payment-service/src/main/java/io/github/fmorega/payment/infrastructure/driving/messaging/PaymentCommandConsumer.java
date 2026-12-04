package io.github.fmorega.payment.infrastructure.driving.messaging;

import io.github.fmorega.payment.application.model.AuthorizePaymentCommand;
import io.github.fmorega.payment.application.ports.driving.AuthorizePaymentServicePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentCommandConsumer {

  private final JsonMapper jsonMapper;
  private final AuthorizePaymentServicePort authorizePaymentServicePort;

  @KafkaListener(topics = "payment.commands", groupId = "payment-service")
  public void consume(ConsumerRecord<String, String> record) {
    Envelope envelope = jsonMapper.readValue(record.value(), Envelope.class);

    validate(envelope, record.key());

    Payload payload = envelope.payload();

    var command = new AuthorizePaymentCommand(
      envelope.messageId(), payload.orderId(), envelope.sagaId(),
      envelope.correlationId(), payload.totalAmount(),
      payload.currency(), payload.paymentMethodReference());

    log.info("Payment command received: messageId={}, orderId={}, partition={}, offset={}",
      command.messageId(), command.orderId(), record.partition(), record.offset());

    authorizePaymentServicePort.authorizePayment(command);
  }

  private void validate(Envelope envelope, String key) {
    if (envelope.version() != 1 || !"AuthorizePayment".equals(envelope.messageType())) {
      throw new IllegalArgumentException("Unsupported payment command");
    }

    Payload payload = Objects.requireNonNull(envelope.payload());

    if (envelope.messageId() == null || envelope.sagaId() == null
      || envelope.correlationId() == null || envelope.causationId() == null
      || payload.orderId() == null
      || !Objects.equals(envelope.aggregateId(), payload.orderId())
      || !Objects.equals(envelope.sagaId(), payload.sagaId())
      || !Objects.equals(key, payload.orderId().toString())) {
      throw new IllegalArgumentException("Inconsistent payment command");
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
    BigDecimal totalAmount,
    String currency,
    String paymentMethodReference
  ) {
  }
}
