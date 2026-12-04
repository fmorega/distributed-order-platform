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
}
