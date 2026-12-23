# Notification

Notification owns delivery requests and recipient-facing notification state. It supports EMAIL, SMS, IN_APP and PUSH channel identifiers, template keys, JSON payload text, idempotency keys, delivery attempts and retry scheduling.

## Reliability boundary
Notification records are persisted before delivery. A unique idempotency key prevents duplicate request creation. Delivery workers may claim pending/retryable rows, call a channel adapter, and transition to SENT or FAILED with a next-attempt timestamp. Consumers and adapters must be idempotent because broker delivery is at-least-once.

## Security and privacy
Recipient identity is the OIDC subject. Payloads must not contain credentials, payment-card data, or unnecessary personal information. Provider credentials belong in secret management, never in the repository.

## Remaining integration
The schema and persistence model are the foundation only. A production worker still needs atomic row claiming/locking, retry backoff and dead-letter policy, RabbitMQ topology, transactional outbox publishing, provider adapters, and operational metrics. No notification is claimed as delivered until a provider confirms it.


## RabbitMQ consumer and inbox idempotency

The application consumes `notification.requested` from the durable queue. The consumer validates the message headers and payload against the notification row created in the same transaction as the outbox event. It records the broker event ID in `PROCESSED_MESSAGES`; the primary key makes redelivery idempotent. The listener transaction commits before the container acknowledges the delivery. Invalid message headers/payloads are rejected without requeue and routed to the durable dead-letter queue; transient database failures are allowed to be retried by the broker.

This consumer currently confirms durable intake only. It deliberately does **not** mark a notification as SENT or claim that email/SMS/push was delivered. A channel-specific delivery provider and its retry lifecycle are a separate implementation step.
