package io.github.fmorega.order.infrastructure.driven.persistence.repository;

import io.github.fmorega.order.infrastructure.driven.persistence.model.OrderSagaMO;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface OrderSagaJpaRepository extends JpaRepository<OrderSagaMO, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT s FROM OrderSagaMO s WHERE s.id = :sagaId")
  Optional<OrderSagaMO> findByIdForUpdate(@Param("sagaId") UUID sagaId);
}
