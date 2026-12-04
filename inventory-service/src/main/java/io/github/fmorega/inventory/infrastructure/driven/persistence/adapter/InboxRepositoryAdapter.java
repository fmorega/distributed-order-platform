package io.github.fmorega.inventory.infrastructure.driven.persistence.adapter;

import io.github.fmorega.inventory.application.ports.driven.InboxRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class InboxRepositoryAdapter implements InboxRepositoryPort {

  private final JdbcTemplate jdbcTemplate;

  @Override
  public boolean register(UUID messageId, String messageType, Instant now) {
    int inserted = jdbcTemplate.update("""
                INSERT INTO inbox_messages (message_id, message_type, processed_at)
                VALUES (?, ?, ?)
                ON CONFLICT (message_id) DO NOTHING
                """, messageId, messageType, Timestamp.from(now));

    return inserted == 1;
  }
}
