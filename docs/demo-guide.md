# Hands-on demo guide

Run the [quick start](../README.md#quick-start) first. Use a disposable local environment; the following scenarios create orders and, in explicitly marked tests, modify outbox metadata or stop the local broker. Do not execute fault-injection SQL against production systems.

Fresh inventory starts with 10 units of SKU-001, 5 of SKU-002 and 0 of SKU-003. The examples below assume sufficient available stock; check actual quantities first. Successful orders leave their stock reserved because shipment and reservation consumption are not modeled.

## 1. Successful order

In Bruno, open `api-client/bruno`, select `Local`, and execute **Create order - Successful payment**. It submits one unit each of SKU-001 and SKU-002, using `pm_test_success`.

Expected: `201 Created`, status `PENDING`. After the asynchronous workflow, execute **Get last order**. Expected final status: `CONFIRMED`. The initial GET may still show `PENDING`; retry after processing. Do not use a sequential collection run as an immediate end-to-end assertion.

## 2. Insufficient stock

Execute **Create order - Insufficient stock**, then **Get last order** after processing. Expected: `CANCELLED`; SKU-003 has no stock, and no partial reservation should be made for SKU-001.

In `inventory_db` (55441), compare stock before and after:

```sql
SELECT sku, available_quantity, reserved_quantity
FROM inventory_stock ORDER BY sku;
```

## 3. Payment rejection and compensation

Execute **Create order - Payment rejected**, then **Get last order**. Expected: `CANCELLED` and the stock returned to the values observed before the request.

To observe the intermediate states, stop Payment Service before creating the rejected-payment order. Wait until Order reaches `WAITING_PAYMENT`. Stop Inventory Service, then start Payment. The saga should enter `COMPENSATING` while the order stays `PENDING`. Restart Inventory. The release completes and Order becomes `CANCELLED`.

Inspect `order_db` (55440):

```sql
SELECT o.id, o.status AS order_status, s.status AS saga_status,
       s.failure_reason, s.updated_at
FROM orders o JOIN order_sagas s ON s.order_id = o.id
ORDER BY o.created_at DESC;
```

Inspect `inventory_db` (55441), replacing `ORDER_ID` with the actual cancelled order UUID:

```sql
SELECT order_id, sku, quantity, status
FROM inventory_reservations
WHERE order_id = 'ORDER_ID' ORDER BY sku;
```

Expected: both reservation rows are `RELEASED`. In `payment_db` (55442), `payment_authorizations` contains a `REJECTED` authorization with its reason.

## 4. Duplicate compensation delivery

Use the cancelled payment-rejection order from the previous test. In the **local** `order_db`, deliberately requeue its published release command, retaining its original message ID:

```sql
UPDATE outbox_messages SET published_at = NULL
WHERE aggregate_id = 'ORDER_ID'
  AND message_type = 'ReleaseInventory'
  AND published_at IS NOT NULL
RETURNING id, message_type;
```

Expected: Inventory logs `Duplicate release command ignored`, and stock remains unchanged. This demonstrates repeated delivery of the same command identity, not repeated POST idempotency.

## 5. Invalid Kafka message and DLT

From the repository root, with the three applications and Kafka running:

```bash
printf '%s\n' '{"version":99,"messageType":"InvalidCommand"}' | \
  docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
  --bootstrap-server kafka:19092 --topic inventory.commands
```

Read the dead-letter topic:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server kafka:19092 --topic inventory.commands.DLT \
  --from-beginning --timeout-ms 10000 --formatter-property print.key=true
```

Expected: the invalid message is present. Existing DLT records may also be printed; a timeout when no more records arrive is normal. The consumer should not remain blocked indefinitely on this validation error.

## 6. Recovery after a broker outage

With all applications running, stop only the local Kafka broker:

```bash
docker compose stop kafka
```

Create a successful order with available stock using Bruno. The POST should still return `201` and `PENDING`. In `order_db`, inspect the newly created outbox message:

```sql
SELECT id, aggregate_id, message_type, attempts, published_at
FROM outbox_messages
ORDER BY created_at DESC LIMIT 10;
```

Expected: its `ReserveInventory` message is unpublished; `attempts` increases after failed publication attempts. Restore Kafka:

```bash
docker compose start kafka
```

Without repeating the POST or restarting the applications, query the same order. Expected final status: `CONFIRMED`, provided stock is sufficient. The development run observed two failed publication attempts followed by successful saga completion.

## 7. Spring Batch reconciliation

The original development demonstration recovered two historical orders whose Kafka commands had expired. Their outbox rows were still available. Both were requeued with their original message IDs and eventually reached `CANCELLED` through normal business rules (one stock rejection, one payment rejection followed by inventory release).

A fresh installation will not contain these historical orders. To exercise the replay mechanism without deleting Kafka data, use this controlled alternative:

1. Stop Inventory Service; keep Order, Payment and Kafka running.
2. Create a successful order with sufficient stock. Verify its saga is `WAITING_INVENTORY` and its `ReserveInventory` outbox row has a non-null `published_at`.
3. Leave the saga unchanged for more than five minutes (the default threshold). Stop Order Service.
4. Restart Order with `--spring.batch.job.enabled=true reconciliationRun=demo-001` as IDE program arguments, using a unique parameter value for every distinct run. Keep Inventory stopped until the Batch execution and re-publication are visible.
5. Check the Batch metadata and reconciliation audit, then start Inventory. Both the original and replayed records may be delivered; the shared message ID should prevent repeated reservation.
6. Query the order and verify it reaches the appropriate terminal state. Remove the Batch arguments from the ordinary IDE run configuration.

This alternative demonstrates stale-saga detection and same-ID replay; it is not the same as reproducing historical Kafka retention expiry. Its full fresh-install sequence has not yet been validated in the development session.

In `order_db`:

```sql
SELECT i.job_name, e.job_execution_id, e.status,
       e.start_time, e.end_time, e.exit_code
FROM batch_job_instance i
JOIN batch_job_execution e ON e.job_instance_id = i.job_instance_id
ORDER BY e.job_execution_id DESC;
```

```sql
SELECT saga_id, saga_status, command_id, action, reason, checked_at
FROM saga_reconciliation ORDER BY checked_at DESC;
```

Expected for an eligible published command: a `COMPLETED` Batch job and an audit row with `REQUEUED`. Job completion indicates that reconciliation ran, not that every saga has already finished.

## 8. Unit tests and cleanup

```bash
mvn clean verify
```

The five focused unit test classes contain thirteen scenarios across the three services. Further strict concurrency and failure-window tests are deferred.

Stop the Java applications from the IDE or with Ctrl+C in their terminals. Stop infrastructure without removing data:

```bash
docker compose stop
```

Do not use `docker compose down -v` unless you deliberately intend to delete local databases and Kafka volumes. No reset is required for normal use.
