# Analytics

Analytics is an event-driven read model consuming metadata from the shared `prouzal.events` exchange. It stores event ID, type, aggregate type/ID and receive time only; event payloads and learner personal data are not persisted. Event ID is the primary key for idempotency.

Admin APIs (all times are ISO-8601 instants and use the half-open interval [from,to)):
- `GET /api/v1/admin/analytics/events?from={from}&to={to}`: total and per-type event counts.
- `GET /api/v1/admin/analytics/education?from={from}&to={to}`: aggregate educational activity indicators.

Queue: `prouzal.analytics.events`; dead-letter queue: `prouzal.analytics.events.dead`. Both endpoints require the ADMIN role.

## Educational indicator definitions

The education summary is deliberately computed from the metadata read model only:
- `enrollmentCreatedEvents`: count of `enrollment.created` events. Reactivating a cancelled enrollment emits another creation event, so this is event volume, not a count of distinct new students or current enrollments.
- `enrollmentCompletedEvents`: count of `enrollment.completed` events received in the selected interval. These can belong to enrollments created before the interval.
- `activeEnrollmentsWithProgress`: distinct enrollment aggregate IDs with at least one `lesson.progress.recorded` event in the interval. This is not a distinct learner count.
- `lessonProgressEvents`: count of progress-recording events, including updates to existing lesson progress.
- `assessmentAttemptsStarted` and `assessmentAttemptsSubmitted`: distinct attempt aggregate IDs with the corresponding lifecycle event in the interval. The ratio of these values is not a cohort submission rate because a start and its submission may fall in different intervals.

No learner subjects, names, email addresses, course content, grades or answer data are exposed by these reports.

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

These indicators are operational event aggregates, not complete learning-outcome analytics. The current model cannot truthfully calculate current enrollment stock, unique learner counts, course-level completion rates, cohort conversion, assessment average scores/pass rates, course rankings, attendance outcomes, or revenue. Invoice events do not mean that money was collected: payment checkout, trusted provider settlement and paid-invoice events are not enabled. Detailed participant presence heartbeats and manual attendance edits are not included in analytics events.

Retention, partitioning, rollups and operational monitoring are required before high-volume production use. Avoid adding payloads containing learner personal data to the analytics read model.
