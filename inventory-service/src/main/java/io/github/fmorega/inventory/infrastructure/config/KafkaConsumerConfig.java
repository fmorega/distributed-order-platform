package io.github.fmorega.inventory.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.util.Map;

@Configuration
public class KafkaConsumerConfig {

  @Bean
  public DefaultErrorHandler kafkaErrorHandler() {
    var handler = new DefaultErrorHandler(
      new FixedBackOff(3000L, FixedBackOff.UNLIMITED_ATTEMPTS));

    handler.setClassifications(Map.of(), true);

    return handler;
  }
}
