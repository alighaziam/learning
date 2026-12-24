# Learning bounded context

## Scope
The Learning module owns learner enrollments and lesson progress. It does not own course or lesson content. Enrollment accepts a course only when the Catalog bounded context reports it as published. Learner identity comes from the authenticated OIDC JWT subject; the module never accepts a learner ID from request input.

## API
- `GET /api/v1/me/learning/offerings?courseId={id}`: list active offerings for the course in classrooms where the authenticated learner is a current roster member.
- `POST /api/v1/me/learning/enrollments?courseId={id}&offeringId={optional-id}`: enroll in a published course, optionally under a selected classroom offering. Repeating a request for the same course/offering returns the existing enrollment; a cancelled enrollment is reactivated with its previous progress intact.
- `GET /api/v1/me/learning/enrollments`: current learner's enrollments, with server-side pagination, status filter, course-id search, allow-listed sorting and stable ID tie-breaker.
- `GET /api/v1/me/learning/enrollments/{id}`: enrollment details, scoped to the current learner.
- `POST /api/v1/me/learning/enrollments/{id}/cancel`: cancel the current learner's active enrollment; repeating cancellation is safe.
- `PUT /api/v1/me/learning/enrollments/{id}/progress`: upsert a published lesson's completion and last playback position.
- `GET /api/v1/me/learning/enrollments/{id}/progress`: progress rows ordered by latest update.

## Data ownership and rules
- `LEARNING_ENROLLMENTS` is unique by OIDC subject, course ID and offering ID. A function-based unique index treats NULL as a distinct legacy context, so an older unattributed enrollment can coexist with a new class-specific enrollment. Each enrollment has an optimistic-lock version.
- When `offeringId` is supplied, the app-layer academic adapter verifies the offering is active, matches the requested course, and the learner is a current classroom member. The offering and roster rows are locked during this check to serialize against course removal and roster changes.
- `OFFERING_ID` is immutable after enrollment creation. Legacy rows remain NULL; they are not retroactively assigned to a classroom. New class-specific enrollments use separate rows rather than rewriting the old record.
- `LEARNING_LESSON_PROGRESS` is unique by enrollment and lesson ID and stores completion plus resume position in seconds.
- Course and lesson identifiers are references only. No Catalog or Content entity/repository is imported into this module.
- All learner reads and writes are scoped by JWT subject. IDs supplied by clients cannot select another learner's enrollment.
- Cancellation is idempotent for already-cancelled enrollments. Completed enrollments cannot be cancelled; cancelled enrollments cannot record further lesson progress.
- Progress can only be changed while an enrollment is ACTIVE. Completed and cancelled enrollments are immutable through the progress API.
- Learning calls the Content public port to validate that a lesson is published and belongs to the enrolled course. It obtains the current published lesson IDs through that port; it does not query Content tables directly.
- An enrollment becomes COMPLETED only when every currently published lesson has a completed progress row. Completed progress for archived or unpublished lessons is excluded. A course with no published lessons cannot be completed through progress recording.
- Completion is based on the currently published lesson set. If course owners need a frozen curriculum/version per enrollment, that must be introduced as a separate curriculum snapshot policy before production use.

## Follow-up boundaries
- The current completion rule treats every published lesson as required. Optional lessons, weighted assessments, minimum watch percentages, certificate eligibility, and historical curriculum snapshots are not yet modeled.
- Audit/outbox events, concurrency conflict translation/retry, and Oracle-backed end-to-end migration validation remain follow-up work.
- Oracle migration is forward-only and uses V3 in the shared migration namespace.
