package io.github.fmorega.order.infrastructure.driven.persistence.adapter;

import io.github.fmorega.order.application.ports.driven.SagaReconciliationRepositoryPort;
import io.github.fmorega.order.domain.OrderSagaStatus;
import io.github.fmorega.order.domain.OrderStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class SagaReconciliationRepositoryAdapter implements SagaReconciliationRepositoryPort {

  private final JdbcTemplate jdbcTemplate;

  @Override
  public List<Candidate> findStaleForUpdate(Instant cutoff, int limit) {
    return jdbcTemplate.query("""
      SELECT s.id AS saga_id, s.order_id,
             s.status AS saga_status, o.status AS order_status
      FROM order_sagas s
      JOIN orders o ON o.id = s.order_id
      WHERE s.status IN ('WAITING_INVENTORY', 'WAITING_PAYMENT', 'COMPENSATING')
        AND s.updated_at < ?
        AND NOT EXISTS (
          SELECT 1
          FROM saga_reconciliation r
          WHERE r.saga_id = s.id
            AND r.saga_status = s.status
            AND (r.action = 'REVIEW_REQUIRED' OR r.checked_at >= ?)
        )
      ORDER BY s.updated_at, s.id
      LIMIT ?
      FOR UPDATE OF s SKIP LOCKED
      """, (rs, rowNum) -> new Candidate(
      rs.getObject("saga_id", UUID.class),
      rs.getObject("order_id", UUID.class),
      OrderSagaStatus.valueOf(rs.getString("saga_status")),
      OrderStatus.valueOf(rs.getString("order_status"))
    ), Timestamp.from(cutoff), Timestamp.from(cutoff), limit);
  }

  @Override
  public List<Command> findCommandsForUpdate(Candidate candidate, String messageType) {
    return jdbcTemplate.query("""
      SELECT id, published_at
      FROM outbox_messages
      WHERE aggregate_id = ?
        AND saga_id = ?
        AND correlation_id = ?
        AND message_type = ?
      ORDER BY created_at, id
      FOR UPDATE
      """, (rs, rowNum) -> {
      Timestamp publishedAt = rs.getTimestamp("published_at");

      return new Command(
        rs.getObject("id", UUID.class),
        publishedAt != null ? publishedAt.toInstant() : null
      );
    }, candidate.orderId(), candidate.sagaId(), candidate.orderId(), messageType);
  }

  @Override
  public boolean wasRequeued(Candidate candidate) {
    Boolean exists = jdbcTemplate.queryForObject("""
      SELECT EXISTS (
        SELECT 1
        FROM saga_reconciliation
        WHERE saga_id = ?
          AND saga_status = ?
          AND action = 'REQUEUED'
      )
      """, Boolean.class, candidate.sagaId(), candidate.sagaStatus().name());

    return Boolean.TRUE.equals(exists);
  }

  @Override
  public void requeue(UUID messageId) {
    int updated = jdbcTemplate.update("""
      UPDATE outbox_messages
      SET published_at = NULL
      WHERE id = ?
        AND published_at IS NOT NULL
      """, messageId);

    if (updated != 1) {
      throw new IllegalStateException("Unable to requeue command: " + messageId);
    }
  }

  @Override
  public void recordAction(Candidate candidate, UUID commandId, Action action, String reason, Instant now) {
    jdbcTemplate.update("""
      INSERT INTO saga_reconciliation
        (id, saga_id, saga_status, command_id, action, reason, checked_at)
      VALUES (?, ?, ?, ?, ?, ?, ?)
      """, UUID.randomUUID(), candidate.sagaId(), candidate.sagaStatus().name(),
      commandId, action.name(), reason, Timestamp.from(now));
  }
}
