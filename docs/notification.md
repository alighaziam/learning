# Notification

Notification owns delivery requests and recipient-facing notification state. It supports EMAIL, SMS, IN_APP and PUSH channel identifiers, template keys, JSON payload text, idempotency keys, delivery attempts and retry scheduling.

## Reliability boundary
Notification records are persisted before delivery. A unique idempotency key prevents duplicate request creation. Delivery workers may claim pending/retryable rows, call a channel adapter, and transition to SENT or FAILED with a next-attempt timestamp. Consumers and adapters must be idempotent because broker delivery is at-least-once.

## Security and privacy
Recipient identity is the OIDC subject. Payloads must not contain credentials, payment-card data, or unnecessary personal information. Provider credentials belong in secret management, never in the repository.

## Remaining integration
The schema and persistence model are the foundation only. A production worker still needs atomic row claiming/locking, retry backoff and dead-letter policy, RabbitMQ topology, transactional outbox publishing, provider adapters, and operational metrics. No notification is claimed as delivered until a provider confirms it.
