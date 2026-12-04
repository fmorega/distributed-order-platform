# Distributed Order Platform

**Reliable business workflows across independent systems.**

A Java/Spring Boot backend portfolio project demonstrating how distributed operations can remain consistent, recover from temporary failures and avoid duplicate side effects — without a shared database or a global transaction.

`Java 21` · `Spring Boot 4.1` · `Apache Kafka` · `PostgreSQL 16` · `Spring Batch` · `Docker Compose`

## Why this project exists

Consider an online store where inventory, payments and orders belong to different systems. What happens when stock is reserved but the payment is declined? What if the message broker becomes unavailable just after an order is accepted? How can the system recover an operation that has been stuck for weeks?

This project uses order processing as a practical example of a broader backend engineering problem: **coordinating business operations reliably across system boundaries.** The same patterns are relevant to integrations, logistics, billing, data processing and reconciliation workflows.

- [Business overview (English)](docs/business-overview.md) · [Resumen para clientes (Español)](docs/business-overview.es.md)
- [Architecture](docs/architecture.md) · [Technical design and trade-offs](docs/technical-design.md) · [Hands-on demo guide](docs/demo-guide.md)

## What the platform demonstrates

| Business scenario | Implemented behavior |
| --- | --- |
| Valid order | Inventory is reserved, payment is authorized and the order is confirmed asynchronously. |
| Insufficient stock | The order is cancelled without reserving only part of its items. |
| Payment declined | Previously reserved inventory is released before cancellation is finalized. |
| Duplicate message | Inbox-based deduplication prevents repeated processing of the same message ID. |
| Kafka temporarily unavailable | New orders can be persisted; pending messages are published when the broker recovers. |
| Invalid or unprocessable message | Bounded consumer retries and dead-letter topics isolate failed messages. |
| Stalled workflow | A Spring Batch job detects stale sagas, requeues original commands and records recovery decisions. |

## Architecture

```mermaid
flowchart LR
    C[REST client] --> O[Order Service<br/>Saga orchestrator]
    O <--> K[(Apache Kafka)]
    K <--> I[Inventory Service]
    K <--> P[Payment Service]
    O --> OD[(order_db)]
    I --> ID[(inventory_db)]
    P --> PD[(payment_db)]
    B[Spring Batch reconciliation] --> O
```

Each service owns its PostgreSQL database and exposes its business logic through hexagonal ports and adapters. Kafka transports commands and events. Transactional Outbox and Inbox patterns connect local database transactions to asynchronous messaging.

| Service | Responsibility | HTTP port | PostgreSQL port |
| --- | --- | --- | --- |
| `order-service` | REST API, saga orchestration and reconciliation | 8090 | 55440 |
| `inventory-service` | Stock reservation and release | 8091 | 55441 |
| `payment-service` | Simulated payment authorization | 8092 | 55442 |

Kafka is available locally on port `29092`. Only Order Service exposes the order API used in the demo.

## A successful order

```mermaid
sequenceDiagram
    participant C as Client
    participant O as Order Service
    participant I as Inventory Service
    participant P as Payment Service
    C->>O: POST /api/v1/orders
    Note over O: Persist order + saga + outbox
    O-->>C: 201 Created (PENDING)
    O-->>I: ReserveInventory
    I-->>O: InventoryReserved
    O-->>P: AuthorizePayment
    P-->>O: PaymentAuthorized
    Note over O: Saga COMPLETED / order CONFIRMED
    C->>O: GET /api/v1/orders/{id}
    O-->>C: CONFIRMED
```

The dashed inter-service messages travel through Kafka and are produced from the transactional outbox, not direct HTTP calls.

If payment is declined after stock has been reserved, the saga enters `COMPENSATING`, sends `ReleaseInventory` and waits for `InventoryReleased` before cancelling the order. The order remains `PENDING` during compensation.

## Quick start

### Prerequisites

- JDK 21
- Maven 3.9+ (recommended)
- Docker with Docker Compose v2 and support for `up --wait`
- Bash (macOS, Linux or WSL)
- Bruno or curl for API requests

From the repository root:

```bash
./scripts/bootstrap.sh
mvn clean verify
```

The bootstrap script starts the three PostgreSQL databases and Kafka, waits for readiness, and creates the three application topics and their dead-letter counterparts. Existing data is preserved.

Start the three applications in **separate terminals**, from the repository root:

```bash
# Terminal 1
mvn -pl order-service spring-boot:run
```

```bash
# Terminal 2
mvn -pl inventory-service spring-boot:run
```

```bash
# Terminal 3
mvn -pl payment-service spring-boot:run
```

Alternatively, run `OrderServiceApplication`, `InventoryServiceApplication` and `PaymentServiceApplication` from your IDE using their respective modules. Flyway applies migrations and seeds inventory on a fresh database. The applications run on the host; Docker Compose provides infrastructure only.

### Create an order

```bash
curl -i -X POST http://localhost:8090/api/v1/orders \
  -H 'Content-Type: application/json' \
  -d '{"lines":[{"sku":"SKU-001","quantity":1},{"sku":"SKU-002","quantity":1}],"totalAmount":29.90,"currency":"EUR","paymentMethodReference":"pm_test_success"}'
```

The API returns `201 Created` with an order ID and status `PENDING`. Copy that ID and query the order:

```bash
curl http://localhost:8090/api/v1/orders/ORDER_ID
```

Replace `ORDER_ID` with the returned UUID. Repeat the GET after asynchronous processing has finished. With enough stock and a successful simulated payment, the order becomes `CONFIRMED`.

### Try the Bruno collection

Open `api-client/bruno` as a collection and select the `Local` environment. Run one of the create-order requests, then **Get last order** once the saga has finished. The collection stores the last order ID and expected final status in runtime variables. Confirmed orders consume available stock, so repeated demos depend on current inventory.

For compensation, duplicate delivery, broker failure and Batch recovery, see the [demo guide](docs/demo-guide.md).

## Engineering highlights

- **Saga orchestration:** explicit state transitions and compensating actions instead of global ACID transactions.
- **Transactional Outbox:** business changes and outgoing messages committed together; messages marked published after broker acknowledgment.
- **Transactional Inbox:** message-ID deduplication committed with local business effects.
- **PostgreSQL concurrency controls:** pessimistic locks, ordered SKU processing, `FOR UPDATE SKIP LOCKED`, uniqueness constraints and atomic SQL updates.
- **Failure handling:** bounded Kafka consumer retries, dead-letter recovery and retryable outbox publishing.
- **Reconciliation:** Spring Batch tasklet, persisted job metadata and business-level recovery audit.
- **API-first and hexagonal design:** OpenAPI-generated REST interfaces, MapStruct, JPA/JDBC adapters and Flyway migrations.
- **Traceability:** message, aggregate, saga, correlation and causation identifiers.

## Validation

The following scenarios were exercised in the local development environment: successful end-to-end order, insufficient stock, payment rejection with inventory compensation, duplicate reservation and release delivery, invalid messages in a DLT, exhausted recovery to a DLT, order acceptance during Kafka downtime followed by automatic completion, and reconciliation of two historical stalled sagas.

Thirteen focused unit tests covering core payment, inventory, orchestration and reconciliation use cases also passed locally.

```bash
mvn clean verify
```

These are development-environment demonstrations, not production load or availability benchmarks. Strict concurrent overselling tests and additional failure-window tests are deferred.

## Project structure

```text
distributed-order-platform/
├── order-service/      # REST API, orchestration, reconciliation
├── inventory-service/  # Stock and reservations
├── payment-service/    # Simulated payment gateway
├── api-client/bruno/   # API demo collection
├── scripts/           # Infrastructure bootstrap
├── docs/              # Business and technical documentation
├── compose.yaml
└── pom.xml
```

## Scope and limitations

This is a backend reference implementation, not a production e-commerce product. Payment authorization is simulated; no money is moved. Delivery is at least once with idempotent processing for the implemented scenarios, not a claim of end-to-end exactly-once execution. Kafka is a single local broker. Reconciliation is manually launched and replays a command at most once per saga phase; unresolved cases may require manual review. There is no automatic DLT redrive or HTTP order-creation idempotency key. Production security, deployment, observability and broader integration/concurrency testing remain outside the current scope.

See [technical design](docs/technical-design.md) for the reasoning and remaining risks.
