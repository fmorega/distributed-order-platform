# Technical design and trade-offs

## Local transactions and messaging

Each business step uses a local PostgreSQL transaction. Order creation persists the order, saga and first outbox command together. A consuming service registers the message in its inbox and performs business changes and outgoing message creation in the same transaction. The listener returns only after the transactional use case has completed. Record acknowledgment is used for Kafka consumption.

Outbox publishers poll unpublished rows using `FOR UPDATE SKIP LOCKED`, send the JSON envelope through Kafka and wait for an acknowledgment before setting `published_at`. Failed publication attempts are recorded and pending messages remain eligible for another poll.

A crash after Kafka acknowledges publication but before PostgreSQL commits can result in duplicate delivery. Inbox deduplication uses a primary key on `message_id` and `INSERT ... ON CONFLICT DO NOTHING`. This is at-least-once delivery with idempotent handling in the supported cases, not a distributed exactly-once protocol. The API does not provide an HTTP idempotency key for repeated order creation.

## Message contract

The version-one envelope carries the following fields:

| Field | Role |
| --- | --- |
| `messageId` | Unique message identity, retained when replaying the original command |
| `messageType` | Command or event type |
| `aggregateId` | Order identifier in the current workflow |
| `sagaId` | Saga instance |
| `correlationId` | Order-level trace identifier |
| `causationId` | Identifier of the message that triggered this one; null for initial command |
| `version` | Message schema version |
| `occurredAt` | Message creation timestamp |
| `payload` | Type-specific business data |

Consumers validate supported versions, message types and identifier consistency. The current implementation does not fully verify causation IDs against the exact previously issued command in every branch, and contradictory events need further hardening.

## Concurrency and data integrity

Inventory aggregates repeated SKUs, acquires stock locks in sorted order and checks availability before making reservations. If any SKU is unavailable, no partial reservation is made. Reservations have a unique order/SKU constraint. Release uses persisted reservation quantities rather than trusting caller-provided quantities, updates stock and marks reservations `RELEASED` in the same transaction. Releasing previously released rows does not increase stock again.

Order locks saga rows pessimistically before updating saga state. Payment has a unique order constraint, checks for an existing authorization, and validates consistency of its payment inputs. These controls are intended to prevent duplicate business effects. Strict concurrent overselling and conflicting-command tests are deferred. In particular, a new reservation command ID for an already reserved order is not handled as comprehensively as a replay of the original ID.

JDBC is used for explicit SQL operations that depend on row locking, conflict handling and conditional updates. JPA and MapStruct are used where persistence mapping is useful, including Order and Outbox. This is a deliberate combination, not a requirement to use both technologies everywhere.

## Failure handling

Kafka consumers use a bounded error handler: the initial attempt plus up to three retries with a fixed three-second interval. Explicit `IllegalArgumentException` validation failures are non-retryable, along with Spring Kafka's default fatal classifications. Exhausted messages are published to the source topic's `.DLT` with error metadata. The recoverer is configured to fail when DLT publication fails rather than treating an unsuccessful send as recovery.

DLT isolation allows processing to continue; it does not automatically repair the underlying business state. There is no automatic DLT replay. Outbox publication has its own persistent retries, separate from consumer retries. Its polling currently holds database locks while waiting for broker acknowledgment and does not implement progressive backoff or a terminal failure policy.

## Reconciliation

The `sagaReconciliationJob` is a Spring Batch tasklet within Order Service. It processes at most 100 stale sagas by default, using a five-minute inactivity threshold. The job is disabled at ordinary startup and can be launched explicitly with a distinct job parameter. Flyway manages the Batch metadata schema.

For each candidate, the current saga phase determines the expected command: `ReserveInventory`, `AuthorizePayment` or `ReleaseInventory`. If a unique command is already pending, the normal outbox publisher is left to handle it. If the command is published and has not been requeued for this phase, reconciliation clears `published_at` while retaining the original message ID and writes a `REQUEUED` audit entry atomically. If a previously replayed and republished command has not resolved the saga after the grace period, or a suitable unique command cannot be identified, it records `REVIEW_REQUIRED`.

Reconciliation does not fabricate business outcomes. A subsequent valid event can still advance a saga flagged for review. A replay may be ignored by the participant's inbox if the original command was processed but its response was lost. This case is not automatically repaired by the current job. There is also no automatic escalation while a command remains unpublished indefinitely. Scheduling, monitoring and a more complete response-recovery policy would be natural production extensions.

## Design decisions

| Decision | Rationale | Trade-off |
| --- | --- | --- |
| Orchestrated saga | Centralized visibility of workflow state and compensation rules | Order owns orchestration complexity |
| Database per service | Explicit ownership and independent local transactions | Eventual consistency and cross-service investigation |
| Polling outbox instead of CDC | Small, reproducible local infrastructure | Polling delay and database locking overhead |
| Inbox deduplication | Protects local effects from repeated message IDs | Requires retention and replay policies |
| Deterministic simulated payment gateway | Reproducible business scenarios with no external charges | Does not demonstrate external provider failure windows |
| Bounded tasklet | Simple maintenance operation with auditable outcomes | One transaction for a bounded set; not a large-volume batch benchmark |
| Focused unit tests and manual end-to-end scenarios | Protect core rules without testing framework internals | Does not replace automated integration, concurrency or load tests |

## Production considerations

A real payment gateway requires provider-backed idempotency keys and explicit handling of uncertain external results. Additional work would include security and secrets management, authentication, observability and alerting, Kafka replication and retention policies, automated integration and load tests, deployment automation, and operational procedures for DLT and reconciliation. The local demonstration intentionally does not claim these capabilities.
