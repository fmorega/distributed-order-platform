package io.github.fmorega.payment.infrastructure.driven.persistence.adapter;

import io.github.fmorega.payment.application.ports.driven.PaymentRepositoryPort;
import io.github.fmorega.payment.domain.PaymentAuthorization;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class PaymentRepositoryAdapter implements PaymentRepositoryPort {

  private final JdbcTemplate jdbcTemplate;

  @Override
  public Optional<PaymentAuthorization> findByOrderId(UUID orderId) {
    return jdbcTemplate.query("""
                SELECT id, order_id, saga_id, total_amount, currency,
                       payment_method_reference, status, failure_reason, created_at
                FROM payment_authorizations
                WHERE order_id = ?
                """, (rs, rowNum) -> new PaymentAuthorization(
      rs.getObject("id", UUID.class),
      rs.getObject("order_id", UUID.class),
      rs.getObject("saga_id", UUID.class),
      rs.getBigDecimal("total_amount"),
      rs.getString("currency"),
      rs.getString("payment_method_reference"),
      PaymentAuthorization.Status.valueOf(rs.getString("status")),
      rs.getString("failure_reason"),
      rs.getTimestamp("created_at").toInstant()
    ), orderId).stream().findFirst();
  }

  @Override
  public boolean insert(PaymentAuthorization payment) {
    int inserted = jdbcTemplate.update("""
                INSERT INTO payment_authorizations
                    (id, order_id, saga_id, total_amount, currency,
                     payment_method_reference, status, failure_reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (order_id) DO NOTHING
                """, payment.id(), payment.orderId(), payment.sagaId(),
      payment.totalAmount(), payment.currency(), payment.paymentMethodReference(),
      payment.status().name(), payment.failureReason(), Timestamp.from(payment.createdAt()));

    return inserted == 1;
  }
}
