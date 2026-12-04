# Business overview

## Keeping operations consistent when systems fail

Many organizations rely on several applications to complete a single business operation. A sale might require an inventory system, a payment provider and an order management system. A failure between those steps can leave inconsistent records, duplicate work or an operation that nobody knows how to finish.

Distributed Order Platform is a working backend demonstration of how to manage those situations. It uses online orders as an understandable example rather than trying to provide a complete online store.

## Five practical capabilities

| Business problem | Demonstrated solution | Potential benefit |
| --- | --- | --- |
| One part of an operation succeeds but another fails | Compensating actions restore stock after a declined payment | Fewer inconsistent records and unnecessary reservations |
| A message is delivered again | Previously processed message IDs are recognized | Avoid repeating the same business effects |
| A communication system temporarily stops | Accepted work is stored and published after recovery | Reduce lost work and avoid resubmitting the same operation |
| A faulty message cannot be processed | Failed messages are isolated for investigation | Other operations can continue processing |
| An old operation remains unfinished | A reconciliation job finds it and attempts controlled recovery | Reduce manual investigation and identify cases requiring review |

## Examples from the local demonstration

**A rejected payment.** The system reserved two units of one product and one of another. Payment was declined while the inventory service was stopped. The order remained pending until that service was restarted and returned the stock. Both quantities returned to their original values, and the order was then cancelled.

**A messaging outage.** A new order was accepted while Kafka was stopped. Its outgoing command remained stored in PostgreSQL, with two failed publication attempts observed. When Kafka was restarted, the order completed without a second submission or a restart of the applications.

**Historical recovery.** Two orders from November 2026 were still waiting for inventory in December. Spring Batch recovered their original commands and recorded the action. Both orders reached valid terminal outcomes: one was cancelled for insufficient stock, the other after a declined simulated payment and stock compensation. Recovery means reaching a consistent outcome, not forcing approval.

## Where these ideas apply

The same approaches can be adapted to logistics, invoicing, financial reconciliation, integrations between ERP systems, scheduled data processing and other multi-stage workflows. Typical consulting tasks include investigating duplicate operations, designing reliable integrations, recovering stalled jobs and improving backend consistency.

These are transferable engineering patterns, not claims that this demo implements those industries' full requirements. In particular, real financial systems require provider-supported idempotency, security, regulatory controls and stronger operational guarantees.

## What is actually delivered

Three independent backend services, local infrastructure, a REST API, reproducible scenarios, reconciliation logic and focused unit tests. No real payment provider or production deployment is included. This project demonstrates technical capabilities and design decisions rather than measured customer ROI or a ready-to-sell commerce platform.

[Technical architecture](architecture.md) · [Demo guide](demo-guide.md) · [Spanish version](business-overview.es.md)
