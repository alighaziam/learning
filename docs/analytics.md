# Analytics

Analytics is an event-driven read model consuming metadata from the shared `prouzal.events` exchange. It stores event ID, type, aggregate type/ID and receive time only; event payloads and learner personal data are not persisted. Event ID is the primary key for idempotency.

Admin API: `GET /api/v1/admin/analytics/events?from={ISO-8601}&to={ISO-8601}` returns total and per-type event counts for the half-open interval [from,to). Queue: `prouzal.analytics.events`; dead-letter queue: `prouzal.analytics.events.dead`.

## Current event coverage

Transactional outbox producers currently emit metadata events for:
- Course creation, update, publication, status change and archival.
- Lesson creation, update, publication, status change and archival.
- Learner enrollment, cancellation, lesson progress and enrollment completion.
- Assessment creation, publication, archival, attempt start and submission.
- Invoice creation, issue and void.
- Notification requests, including in-app homework notifications.
- Online classroom session scheduling, start and end, plus breakout room creation and assignment changes.

The outbox row is written in the same database transaction as its business change. The publisher forwards event metadata through RabbitMQ; the Analytics consumer records only metadata and receive time. Duplicate broker deliveries are idempotent by event ID.

## Scope and limitations

This is event-volume reporting, not yet revenue, engagement, completion funnels, learner-level outcomes or course performance analytics. Invoice events do not mean that money was collected: payment checkout, trusted provider settlement and paid-invoice events are not enabled. Detailed participant presence heartbeats, learner-level attendance outcomes, and manual attendance edits are not included in analytics events. Session lifecycle and breakout-room configuration events are included.

Retention, partitioning, rollups, dashboards and operational monitoring are required before high-volume production use. Avoid adding payloads containing learner personal data to the analytics read model.
