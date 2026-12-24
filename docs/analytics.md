# Analytics

Analytics is an event-driven read model consuming metadata from the shared `prouzal.events` exchange. It stores event ID, type, aggregate type/ID and receive time only; event payloads and learner personal data are not persisted. Event ID is the primary key for idempotency.

Admin APIs (all times are ISO-8601 instants and use the half-open interval [from,to)):
- `GET /api/v1/admin/analytics/events?from={from}&to={to}`: total and per-type event counts.
- `GET /api/v1/admin/analytics/education?from={from}&to={to}`: aggregate educational activity indicators.
- `GET /api/v1/admin/analytics/assessment-performance?from={from}&to={to}`: course-level assessment outcomes; maximum interval is 366 days.
- `GET /api/v1/admin/analytics/course-enrollments?from={from}&to={to}`: course-level enrollment snapshot and period activity; maximum interval is 366 days.
- `GET /api/v1/admin/analytics/attendance-performance?from={from}&to={to}`: course-level manual attendance records and completed online-class participation; maximum interval is 366 days.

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
- `completionRatePercent`: current completed enrollments divided by current active plus completed enrollments. Cancelled enrollments are excluded; returns null when there are no active or completed enrollments.
- `progressActivityRatePercent`: current non-cancelled enrollments with at least one progress row updated in `[from,to)`, divided by all current active plus completed enrollments. Returns null when the denominator is zero. This indicates what share of the current non-cancelled enrollment base had recorded progress activity during the interval.

The selected interval is limited to 366 days. The Learning module performs the database aggregations and returns course-level totals only; learner subjects and enrollment IDs are not exposed.

The two percentage metrics combine a period-filtered numerator (for activity) or a current status snapshot (for completion) with current enrollment state. They are intentionally labelled as current-state indicators, not historical snapshots at the end of the selected period. They are not cohort completion rates: a learner enrolled during the selected interval may complete later, and the current status is read at report time. For longitudinal cohort outcomes, a status-history/audit model would be required.

## Course assessment performance

`GET /api/v1/admin/analytics/assessment-performance` composes two bounded-context APIs: Assessment computes the score aggregate using only its own attempt and assessment tables; Catalog supplies course titles for the returned course IDs. The Analytics module does not read Assessment or Catalog tables directly.

For each course, the response includes:
- `assessmentCount`: distinct assessments with at least one submitted attempt in the interval.
- `bestAttemptCount`: number of learner/assessment pairs represented after selecting one attempt per pair.
- `passedAttemptCount`: selected attempts whose score meets that assessment's passing threshold.
- `averageScorePercent`: arithmetic mean of the selected attempts' integer score percentages.
- `passRatePercent`: passed selected attempts divided by selected attempts.

Attempt selection is limited to attempts submitted within `[from,to)` and chooses the highest score per learner and assessment, then latest submission timestamp, then stable attempt ID. This is a best-attempt performance view, not all-attempt performance. Learners who did not submit an assessment during the interval are not included. It is not a cohort completion rate, and course comparisons should be interpreted with the assessment count and selected-attempt volume. The endpoint accepts intervals up to 366 days.

## Attendance and online-class participation

`GET /api/v1/admin/analytics/attendance-performance` returns privacy-safe course-level aggregates for the selected half-open interval `[from,to)`. The endpoint requires ADMIN and accepts a maximum interval of 366 days. Course titles are resolved through Catalog; the response contains no learner subjects, names, notes, or per-learner attendance records.

The report deliberately separates two sources:

**Manually recorded attendance**
- Includes attendance registers with no `ONLINE_SESSION_ID`.
- Counts manual registers and marked records by `PRESENT`, `ABSENT`, `LATE`, and `EXCUSED`.
- Excludes records marked by the `ONLINE:{sessionId}` automation marker, so online-class auto-attendance is not double-counted.
- The counts are marked records, not an attendance rate. A teacher may leave learners unmarked, and the historical class roster is not versioned.

**Online-class participation**
- Includes only online sessions with status `ENDED` whose `STARTS_AT` is in the selected interval.
- Includes participant rows with role `LEARNER`; teachers and breakout-room changes do not increase the learner count.
- A participant meets the half-duration threshold when recorded connected seconds are at least 50% of the scheduled session duration. This matches the automatic attendance threshold.
- `halfDurationRatePercent` is the share of recorded learner participant rows meeting that threshold. Its denominator is participants who joined, not the entire class roster.
- `averageOnlineParticipationPercent` is the mean of each participant's recorded duration divided by scheduled session duration, capped at 100%.
- Sessions with no participant rows still contribute to completed session count, but not to participant averages or threshold-rate denominator.

The endpoint does not claim a whole-class attendance rate, does not count learners who never joined as absent, and does not infer a historical expected roster from the current classroom membership. Online durations are based on heartbeat-confirmed presence and are capped at the last heartbeat plus the existing 30-second grace period.

## Scope and limitations

These indicators are operational event aggregates and course-level best-attempt assessment summaries, not complete learning-outcome analytics. The current model cannot truthfully calculate historical enrollment status snapshots, unique learner counts, cohort completion rates, learner-level rankings, teacher quality rankings, or revenue. The course-enrollment report now includes current-state completion and period activity ratios, but these must not be interpreted as historical or cohort conversion rates. The course enrollment endpoint provides current status distribution, a current-state completion ratio and interval activity ratio, but not a historical status snapshot or cohort conversion rate. Invoice events do not mean that money was collected: payment checkout, trusted provider settlement and paid-invoice events are not enabled. Detailed participant presence heartbeats and manual attendance edits are not included in the generic event read model; attendance performance is instead calculated directly from the attendance and online-session operational records.

Retention, partitioning, rollups and operational monitoring are required before high-volume production use. Avoid adding payloads containing learner personal data to the analytics read model.


## Classroom operational comparison

`GET /api/v1/admin/analytics/classroom-operations?from={from}&to={to}` returns one row per configured classroom (including classrooms with no activity) with its classroom title, grade code and academic-year title. It is an ADMIN-only report and accepts the same half-open interval `[from,to)`, maximum 366 days and future-date guard as the other operational reports.

The response combines classroom-native records only:
- Manual attendance registers and marked records grouped by `CLASSROOM_ID`. Only registers with no `ONLINE_SESSION_ID` are counted; automation-marked `ONLINE:%` records are excluded. Status counts are separate for PRESENT, ABSENT, LATE and EXCUSED.
- Ended online sessions grouped by `CLASSROOM_ID`, using session start time for interval membership. Learner participant rows are counted separately from teacher rows.
- Half-duration participation is the number of recorded learner participant rows whose confirmed duration is at least half the scheduled session duration. The percentage denominator is learners who joined, not the full classroom roster. Average participation is the average participant duration divided by scheduled session duration, capped at 100%.

The report intentionally does not join current classroom membership to historical attendance or online sessions, does not infer absent learners from non-joining participants, and does not copy course-level completion or assessment rates onto classrooms. It is a descriptive operational comparison, not a classroom or teacher quality ranking. Teacher attribution remains incomplete for a fair teacher-performance score; schedule assignments are recurring slots without historical versioning, and an online-session creator is not necessarily the teacher who delivered it.

The report contains classroom labels and aggregates only; it does not expose learner subjects, names, notes or individual attendance rows.


## Teacher operational analytics

The ADMIN-only endpoint `GET /api/v1/admin/analytics/teacher-operations?from=...&to=...` returns aggregate operational indicators by teacher subject:

- Current weekly schedule slot count and minutes are a snapshot of the current recurring timetable. They are intentionally not presented as historical activity for the selected date range because schedule rows do not have effective dates or change history.
- Online session attendance counts only ended sessions in the selected half-open interval `[from,to)` where the teacher has a participant row with `MEMBER_ROLE='TEACHER'`. The session creator is not treated as proof of delivery.
- Online connected minutes sum the recorded teacher participant durations for those sessions.
- Teachers currently assigned to classrooms remain visible even when all reported counts are zero.

The report is descriptive workload/presence information only. It is not a teaching-quality measure, learner-outcome attribution, or teacher ranking. It is ADMIN-only, limited to 366 days, and does not expose learner identities.


## Historical classroom offering foundation

Migration V23 introduces a durable classroom-course offering lifecycle and historical membership/teacher-assignment intervals.

- Assigning a course to a classroom opens an offering. Removing the course closes that offering; reassignment creates a new offering identity.
- Current roster writes also create and close membership-history intervals.
- Administrators can assign a current classroom teacher to a specific active offering and later end that assignment without deleting its history.
- Existing course links and current memberships are backfilled from their recorded creation timestamps. Existing schedules seed a migration-time snapshot of course-specific teacher assignments only when the scheduled teacher is still a current teacher member. Since schedule rows can be edited in place and have no effective dates, this does not assert when that teacher first began teaching the offering.
- Deleted historical roster rows cannot be reconstructed. Legacy course enrollments and assessment attempts are not assigned to a classroom offering because the old records did not preserve that relationship.

ADMIN endpoints:
- `GET /api/v1/admin/classes/{classId}/offerings`
- `GET /api/v1/admin/offerings/{offeringId}/teachers`
- `POST /api/v1/admin/offerings/{offeringId}/teachers`
- `DELETE /api/v1/admin/offerings/{offeringId}/teachers/{assignmentId}`

Classroom-level completion, learning activity and assessment outcomes are now exposed by the ADMIN-only endpoint `GET /api/v1/admin/analytics/classroom-outcomes?from=...&to=...` and the analytics dashboard. The report joins offering metadata to Learning-owned enrollment/progress aggregates and Assessment-owned best-attempt aggregates; the app layer does not read Learning or Assessment tables directly.


## Forward classroom outcome attribution

Migration V24 adds nullable `OFFERING_ID` to `LEARNING_ENROLLMENTS` and `ASSESSMENT_ATTEMPTS`.

- Learners can list eligible active offerings for a course at `GET /api/v1/me/learning/offerings?courseId={courseId}`.
- `POST /api/v1/me/learning/enrollments` accepts optional `offeringId`; the server verifies that the offering is active, matches the course, and the authenticated learner is a current member of its classroom.
- Enrollment identity is unique per learner, course and offering. A class-specific enrollment can coexist with an older NULL-offering enrollment; the legacy row remains unchanged. Re-enrollment in the same offering reactivates its own row.
- Assessment attempts copy the enrollment's offering ID at attempt creation. If the learner has more than one active class offering for the course, the start-attempt request must include the selected `offeringId`; otherwise the server returns a conflict rather than guessing.
- Existing rows stay NULL and must be excluded from classroom-level outcome denominators. Their historical classroom cannot be reconstructed reliably.
- Classroom outcome metrics are published by the following section; legacy NULL-offering rows remain excluded.


## Classroom learning outcome analytics

The ADMIN-only endpoint `GET /api/v1/admin/analytics/classroom-outcomes?from=...&to=...` returns one row per classroom-course offering, including active/completed/cancelled enrollment counts, current completion rate, progress activity during the selected interval, and assessment participation/outcomes.

- Enrollment counts are the current offering-specific snapshot. Completion rate is `completed / (active + completed)`; cancelled enrollments are excluded. It is not a historical snapshot at the end of the selected interval.
- Progress activity counts distinct non-cancelled offering enrollments with at least one progress row updated in the half-open interval `[from,to)`; the activity rate uses the current active+completed denominator.
- Assessment aggregation is owned by Assessment. It selects the best submitted attempt per learner, assessment and offering within the selected submission interval, ordered by score descending, submission timestamp descending, then stable attempt ID. It reports distinct learners who submitted at least one assessment, best-attempt count, average score percentage and pass rate.
- Offering identity is carried from the learner's enrollment into each newly started assessment attempt. The app combines the module-owned aggregates with academic offering/class/year metadata and course titles.
- Legacy enrollment and attempt rows with NULL `OFFERING_ID` are excluded; their historical classroom cannot be reconstructed. No backfill or inferred attribution is performed.
- Offerings with no current enrollment or assessment activity remain visible with zero counts and null rates where denominators are zero.
- Date intervals are half-open and limited to 366 days. The report is aggregate-only and ADMIN-only; it exposes no learner subjects, names, individual grades, or teacher ranking.

These metrics compare recorded learning outcomes for class-course offerings, not teaching quality. A class with more assessments or a different assessment mix is not directly comparable without cohort and assessment-design normalization.


## Historical enrollment status transitions

The ADMIN-only endpoint `GET /api/v1/admin/analytics/enrollment-status-trends?from=...&to=...` returns daily counts of enrollment status transitions in the selected half-open interval `[from,to)`. The interval is limited to 366 days and grouped by UTC calendar day.

Migration V25 creates the append-only `LEARNING_ENROLLMENT_STATUS_HISTORY` table. Learning writes a status row in the same transaction as each new enrollment and each actual status change:
- `ACTIVE`: first activation or reactivation after cancellation.
- `COMPLETED`: transition to completed after all published lessons are completed.
- `CANCELLED`: transition to cancelled.

Repeated cancellation requests and progress updates that do not change enrollment status do not create duplicate history rows. The table stores enrollment/course/offering references, status and effective timestamp only; it does not store learner subjects or other personal data. The Learning module owns the history and returns daily aggregates; the app layer does not query Learning tables directly.

**Historical boundary:** existing enrollments are deliberately not backfilled. Their current `STATUS` and `UPDATED_AT` do not reveal all prior transitions or their exact timestamps, and synthesizing that history would create false historical trends. The trend therefore grows prospectively from the V25 deployment onward and must not be interpreted as a complete historical series before that date. Legacy and new records can coexist; only actual recorded transitions are counted.
