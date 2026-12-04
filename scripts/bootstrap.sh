#!/usr/bin/env bash

set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

echo "=========================================="
echo " Distributed Order Platform - Bootstrap"
echo "=========================================="

echo "[1/4] Starting PostgreSQL and Kafka..."

docker compose up -d --wait --wait-timeout 120 \
  order-db inventory-db payment-db kafka

echo "[2/4] Waiting for Kafka..."

KAFKA_READY=false

for attempt in $(seq 1 30); do
  if docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh \
    --bootstrap-server kafka:19092 --list > /dev/null 2>&1; then
    KAFKA_READY=true
    break
  fi

  echo "Waiting for Kafka (attempt $attempt/30)..."
  sleep 2
done

if [ "$KAFKA_READY" != "true" ]; then
  echo "ERROR: Kafka is not available"
  exit 1
fi

echo "[3/4] Creating Kafka topics..."

for TOPIC in \
  inventory.commands \
  payment.commands \
  order-saga.events \
  inventory.commands.DLT \
  payment.commands.DLT \
  order-saga.events.DLT
do
  docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh \
    --bootstrap-server kafka:19092 \
    --create \
    --if-not-exists \
    --topic "$TOPIC" \
    --partitions 3 \
    --replication-factor 1
done

echo "[4/4] Infrastructure status..."

docker compose ps

echo ""
echo "Infrastructure ready."
echo ""
echo "Order database:     localhost:55440"
echo "Inventory database: localhost:55441"
echo "Payment database:   localhost:55442"
echo "Kafka:              localhost:29092"
echo ""
echo "Start the three Spring Boot applications:"
echo ""
echo "mvn -pl order-service spring-boot:run"
echo "mvn -pl inventory-service spring-boot:run"
echo "mvn -pl payment-service spring-boot:run"
echo ""
echo "Order API: http://localhost:8090/api/v1/orders"
