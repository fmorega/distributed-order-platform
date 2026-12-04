package io.github.fmorega.order.application.ports.driven;

import io.github.fmorega.order.domain.OrderSaga;

import java.util.Optional;
import java.util.UUID;

public interface OrderSagaRepositoryPort {

  OrderSaga save(OrderSaga saga);

  Optional<OrderSaga> findByIdForUpdate(UUID sagaId);
}
