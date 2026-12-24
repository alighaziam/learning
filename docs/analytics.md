# Analytics

Analytics is an event-driven read model consuming metadata from the shared `prouzal.events` exchange. It stores event ID, type, aggregate type/ID and receive time only; event payloads and learner personal data are not persisted. Event ID is the primary key for idempotency.

Admin APIs (all times are ISO-8601 instants and use the half-open interval [from,to)):
- `GET /api/v1/admin/analytics/events?from={from}&to={to}`: total and per-type event counts.
- `GET /api/v1/admin/analytics/education?from={from}&to={to}`: aggregate educational activity indicators.
- `GET /api/v1/admin/analytics/assessment-performance?from={from}&to={to}`: course-level assessment outcomes; maximum interval is 366 days.
- `GET /api/v1/admin/analytics/course-enrollments?from={from}&to={to}`: course-level enrollment snapshot and period activity; maximum interval is 366 days.
- `GET /api/v1/admin/analytics/online-attendance?from={from}&to={to}`: course-level online session presence duration and linked attendance outcomes; maximum interval is 366 days.

Queue: `prouzal.analytics.events`; dead-letter queue: `prouzal.analytics.events.dead`. Both endpoints require the ADMIN role.

## Educational indicator definitions

The education summary is deliberately computed from the metadata read model only:
- `enrollmentCreatedEvents`: count of `enrollment.created` events. Reactivating a cancelled enrollment emits another creation event, so this is event volume, not a count of distinct new students or current enrollments.
- `enrollmentCompletedEvents`: count of `enrollment.completed` events received in the selected interval. These can belong to enrollments created before the interval.
- `activeEnrollmentsWithProgress`: distinct enrollment aggregate IDs with at least one `lesson.progress.recorded` event in the interval. This is not a distinct learner count.
- `lessonProgressEvents`: count of progress-recording events, including updates to existing lesson progress.
- `assessmentAttemptsStarted` and `assessmentAttemptsSubmitted`: distinct attempt aggregate IDs with the corresponding lifecycle event in the interval. The ratio of these values is not a cohort submission rate because a start and its submission may fall in different intervals.

No learner subjects, names, email addresses, course content, individual grades or answer data are exposed by these reports. Course-level assessment outcome aggregates are described below.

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

## Course enrollment and engagement

`GET /api/v1/admin/analytics/course-enrollments` composes Learning-owned enrollment and progress aggregates with course titles obtained from Catalog. The application analytics controller does not read Learning or Catalog tables directly.

For each course, the response includes:
- `totalEnrollments`: all retained enrollment records, including cancelled records.
- `activeEnrollments`, `completedEnrollments`, and `cancelledEnrollments`: current status counts at query time; these are a current snapshot, not historical status as of the selected interval.
- `newEnrollmentsInPeriod`: records whose original `ENROLLED_AT` falls within `[from,to)`. Reactivating a cancelled enrollment does not change `ENROLLED_AT`, so reactivations are not counted as new enrollments.
- `enrollmentsWithProgressInPeriod`: distinct non-cancelled enrollment IDs with at least one lesson-progress row updated within `[from,to)`. This is an active-enrollment count, not a unique learner count or a count of all progress events.

The selected interval is limited to 366 days. The Learning module performs the database aggregations and returns course-level totals only; learner subjects and enrollment IDs are not exposed.

## Course assessment performance

`GET /api/v1/admin/analytics/assessment-performance` composes two bounded-context APIs: Assessment computes the score aggregate using only its own attempt and assessment tables; Catalog supplies course titles for the returned course IDs. The Analytics module does not read Assessment or Catalog tables directly.

For each course, the response includes:
- `assessmentCount`: distinct assessments with at least one submitted attempt in the interval.
- `bestAttemptCount`: number of learner/assessment pairs represented after selecting one attempt per pair.
- `passedAttemptCount`: selected attempts whose score meets that assessment's passing threshold.
- `averageScorePercent`: arithmetic mean of the selected attempts' integer score percentages.
- `passRatePercent`: passed selected attempts divided by selected attempts.

Attempt selection is limited to attempts submitted within `[from,to)` and chooses the highest score per learner and assessment, then latest submission timestamp, then stable attempt ID. This is a best-attempt performance view, not all-attempt performance. Learners who did not submit an assessment during the interval are not included. It is not a cohort completion rate, and course comparisons should be interpreted with the assessment count and selected-attempt volume. The endpoint accepts intervals up to 366 days.

## Online class attendance

`GET /api/v1/admin/analytics/online-attendance` is an ADMIN-only aggregate over online sessions and their linked attendance registers. It groups by course and obtains course titles through Catalog. The endpoint returns no learner subjects, names or individual attendance rows.

The interval filters online sessions by their scheduled `STARTS_AT` instant using `[from,to)`. Each course row contains:
- `sessionCount` and `endedSessionCount`: online sessions scheduled in the interval and the subset currently marked ENDED.
- `learnerParticipants`: learner participant records for those sessions; a learner has one participant row per session, including reconnects.
- `qualifiedAttendance`: learner participant records whose accumulated, heartbeat-capped duration is at least half the scheduled session duration. This matches the current automatic attendance threshold.
- `averageDurationSeconds`: average accumulated connection duration across learner participant records.
- `markedRecords`, `presentRecords`, `absentRecords`, `lateRecords`, and `excusedRecords`: attendance register rows linked to those online sessions, grouped by their final recorded status.

Presence duration and attendance-register status are separate signals. The status counts include manual marks and automatic PRESENT marks; do not add them to qualified attendance as if they were disjoint populations. Sessions without a linked attendance register can still contribute participant duration, but not status counts.

The participant row's `JOINED_AT` is updated on reconnect, so it is not a reliable first-entry timestamp. This report therefore does not claim exact late-arrival or early-departure counts. It also does not infer a class attendance percentage from all classroom members: only users who joined the online session are represented in participant-duration metrics. The selected interval is limited to 366 days.

## Scope and limitations

These indicators are operational event aggregates and course-level best-attempt assessment summaries, not complete learning-outcome analytics. The current model cannot truthfully calculate historical enrollment status snapshots, unique learner counts, cohort completion rates, learner-level rankings, exact late-arrival or early-departure times, or revenue. The course enrollment endpoint provides current status distribution and interval activity, but not a cohort conversion rate or course completion percentage. Invoice events do not mean that money was collected: payment checkout, trusted provider settlement and paid-invoice events are not enabled. Detailed participant presence heartbeats and manual attendance edits are queried from their operational attendance tables for the online attendance report; they are not copied into the event analytics read model.

Retention, partitioning, rollups and operational monitoring are required before high-volume production use. Avoid adding payloads containing learner personal data to the analytics read model.
