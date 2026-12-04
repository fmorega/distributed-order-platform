# Architecture

## System boundaries

```mermaid
flowchart TB
    Client[Bruno / REST client] --> Order[Order Service]
    subgraph Services
        Order <--> Kafka[(Kafka)]
        Inventory[Inventory Service] <--> Kafka
        Payment[Payment Service] <--> Kafka
    end
    Order --> ODB[(order_db)]
    Inventory --> IDB[(inventory_db)]
    Payment --> PDB[(payment_db)]
    Batch[Reconciliation tasklet] --> Order
```

Order is the saga orchestrator. Inventory and Payment are autonomous participants. No service queries another service's database. Batch is an inbound adapter within Order, not a fourth microservice.

## Hexagonal architecture

```mermaid
flowchart LR
    REST[REST / Kafka / Scheduler / Batch] --> IP[Driving ports]
    IP --> UC[Application use cases]
    UC --> D[Domain]
    UC --> OP[Driven ports]
    OP --> AD[Persistence / Kafka / Payment adapters]
```

Package organization follows `domain`, `application` and `infrastructure`. Inbound contracts use `ServicePort`; persistence contracts use `RepositoryPort`. JPA persistence models use the `MO` suffix. The application orchestrates transactions and invokes driven ports. The domain models business states independently of messaging infrastructure.

## Saga state machine

```mermaid
stateDiagram-v2
    [*] --> WAITING_INVENTORY
    WAITING_INVENTORY --> WAITING_PAYMENT: InventoryReserved
    WAITING_INVENTORY --> CANCELLED: InventoryReservationRejected
    WAITING_PAYMENT --> COMPLETED: PaymentAuthorized
    WAITING_PAYMENT --> COMPENSATING: PaymentRejected
    COMPENSATING --> CANCELLED: InventoryReleased
    COMPLETED --> [*]
    CANCELLED --> [*]
```

The externally visible order status is `PENDING` during waiting and compensation, `CONFIRMED` when the saga completes and `CANCELLED` when cancellation completes. Manual reconciliation findings are stored in the audit table, not by forcing a saga into a terminal state.

## Compensating transaction

```mermaid
sequenceDiagram
    participant O as Order
    participant I as Inventory
    participant P as Payment
    O-->>I: ReserveInventory
    I-->>O: InventoryReserved
    O-->>P: AuthorizePayment
    P-->>O: PaymentRejected
    Note over O: COMPENSATING / PENDING
    O-->>I: ReleaseInventory
    Note over I: Release persisted reservations
    I-->>O: InventoryReleased
    Note over O: CANCELLED / CANCELLED
```

Inter-service arrows represent asynchronous messages published through the outbox. Compensation is a new transaction, not a rollback of an already committed transaction in another database.

## Data ownership

| Database | Business tables | Reliability / audit tables |
| --- | --- | --- |
| `order_db` | `orders`, `order_lines`, `order_sagas` | `inbox_messages`, `outbox_messages`, `saga_reconciliation`, `batch_*` |
| `inventory_db` | `inventory_stock`, `inventory_reservations` | `inbox_messages`, `outbox_messages` |
| `payment_db` | `payment_authorizations` | `inbox_messages`, `outbox_messages` |

## Messaging topology

| Topic | Producer | Consumer | Message types |
| --- | --- | --- | --- |
| `inventory.commands` | Order | Inventory | ReserveInventory, ReleaseInventory |
| `payment.commands` | Order | Payment | AuthorizePayment |
| `order-saga.events` | Inventory, Payment | Order | InventoryReserved, InventoryReservationRejected, InventoryReleased, PaymentAuthorized, PaymentRejected |

Each application topic has three partitions and a corresponding `.DLT` topic with three partitions. The local cluster uses one broker and replication factor one. The order ID is used as the key so messages for the same order within a topic map to the same partition. This is not a global ordering guarantee across topics.

See [technical design](technical-design.md) for transaction boundaries, message envelope and trade-offs.
