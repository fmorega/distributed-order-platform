package io.github.fmorega.inventory.infrastructure.driven.persistence.adapter;

import io.github.fmorega.inventory.application.ports.driven.InventoryRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class InventoryRepositoryAdapter implements InventoryRepositoryPort {

  private final JdbcTemplate jdbcTemplate;

  @Override
  public Optional<Integer> findAvailableForUpdate(String sku) {
    return jdbcTemplate.query("""
                SELECT available_quantity
                FROM inventory_stock
                WHERE sku = ?
                FOR UPDATE
                """, (rs, rowNum) -> rs.getInt("available_quantity"), sku)
      .stream().findFirst();
  }

  @Override
  public void reserve(UUID orderId, String sku, int quantity, Instant now) {
    int updated = jdbcTemplate.update("""
                UPDATE inventory_stock
                SET available_quantity = available_quantity - ?,
                    reserved_quantity = reserved_quantity + ?,
                    updated_at = ?
                WHERE sku = ?
                  AND available_quantity >= ?
                """, quantity, quantity, Timestamp.from(now), sku, quantity);

    if (updated != 1) {
      throw new IllegalStateException("Stock reservation failed for SKU: " + sku);
    }

    jdbcTemplate.update("""
                INSERT INTO inventory_reservations
                    (id, order_id, sku, quantity, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'RESERVED', ?, ?)
                """, UUID.randomUUID(), orderId, sku, quantity,
      Timestamp.from(now), Timestamp.from(now));
  }

  @Override
  public int releaseByOrderId(UUID orderId, Instant now) {
    var reservations = jdbcTemplate.query("""
            SELECT sku, quantity, status
            FROM inventory_reservations
            WHERE order_id = ?
            ORDER BY sku
            FOR UPDATE
            """, (rs, rowNum) -> new Reservation(
      rs.getString("sku"),
      rs.getInt("quantity"),
      rs.getString("status")
    ), orderId);

    if (reservations.isEmpty()) {
      throw new IllegalStateException("No reservations found for order: " + orderId);
    }

    int released = 0;

    for (Reservation reservation : reservations) {
      if ("RELEASED".equals(reservation.status())) {
        continue;
      }

      int stockUpdated = jdbcTemplate.update("""
                UPDATE inventory_stock
                SET available_quantity = available_quantity + ?,
                    reserved_quantity = reserved_quantity - ?,
                    updated_at = ?
                WHERE sku = ?
                  AND reserved_quantity >= ?
                """, reservation.quantity(), reservation.quantity(),
        Timestamp.from(now), reservation.sku(), reservation.quantity());

      if (stockUpdated != 1) {
        throw new IllegalStateException("Stock release failed for SKU: " + reservation.sku());
      }

      int reservationUpdated = jdbcTemplate.update("""
                UPDATE inventory_reservations
                SET status = 'RELEASED',
                    updated_at = ?
                WHERE order_id = ?
                  AND sku = ?
                  AND status = 'RESERVED'
                """, Timestamp.from(now), orderId, reservation.sku());

      if (reservationUpdated != 1) {
        throw new IllegalStateException("Reservation release failed for SKU: " + reservation.sku());
      }

      released++;
    }

    return released;
  }

  private record Reservation(String sku, int quantity, String status) {
  }
}
