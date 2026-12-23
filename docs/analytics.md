# Analytics
Event-driven read model consuming metadata from the shared `prouzal.events` exchange. It stores
event ID, type, aggregate type/id and receive time only; payloads and learner personal data are
not persisted. Event ID is the primary key for idempotency.
Admin API: `GET /api/v1/admin/analytics/events?from={ISO-8601}&to={ISO-8601}` returns total
and per-type counts for [from,to). Queue: `prouzal.analytics.events`; dead-letter queue:
`prouzal.analytics.events.dead`.
This is event-volume reporting, not yet revenue, engagement, completion funnels or learning
outcomes. Only emitted events appear; current outbox producer emits notification-request events.
Course publication, enrollment, progress, assessment and billing producers remain outstanding.
Retention, partitioning and rollups are required before high-volume production use.
