package io.github.fmorega.inventory.infrastructure.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Slf4j
@Configuration
public class KafkaConsumerConfig {

  @Bean
  public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {

    var recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
      (record, exception) -> new TopicPartition(record.topic() + ".DLT", record.partition()));

    recoverer.setFailIfSendResultIsError(true);

    var errorHandler = new DefaultErrorHandler(recoverer, new FixedBackOff(3000L, 3L));

    errorHandler.addNotRetryableExceptions(IllegalArgumentException.class);

    errorHandler.setRetryListeners((record, exception, deliveryAttempt) ->
      log.warn("Kafka processing failed: topic={}, partition={}, offset={}, attempt={}, reason={}",
        record.topic(), record.partition(), record.offset(), deliveryAttempt, exception.getMessage()));

    return errorHandler;
  }
}
