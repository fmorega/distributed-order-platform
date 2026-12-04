package io.github.fmorega.inventory.application.ports.driven;

import java.time.Instant;
import java.util.UUID;

public interface InboxRepositoryPort {

  boolean register(UUID messageId, String messageType, Instant now);
}
