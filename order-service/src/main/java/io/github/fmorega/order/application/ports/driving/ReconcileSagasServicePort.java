package io.github.fmorega.order.application.ports.driving;

public interface ReconcileSagasServicePort {

  void reconcile(int staleAfterMinutes, int batchSize);
}
