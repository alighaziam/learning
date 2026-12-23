# Learning bounded context
## Scope
The Learning module owns learner enrollments and lesson progress. It does not own course or lesson content. Enrollment accepts a course only when the Catalog bounded context reports it as published. Learner identity comes from the authenticated OIDC JWT subject; the module never accepts a learner ID from request input.

## API
- `POST /api/v1/me/learning/enrollments?courseId={id}`: enroll in a published course. Repeating an enrollment request returns the existing enrollment.
- `GET /api/v1/me/learning/enrollments`: current learner's enrollments, with server-side pagination, status filter, course-id search, allow-listed sorting and stable ID tie-breaker.
- `GET /api/v1/me/learning/enrollments/{id}`: enrollment details, scoped to the current learner.
- `POST /api/v1/me/learning/enrollments/{id}/cancel`: cancel the current learner's active enrollment; repeating cancellation is safe.
- `PUT /api/v1/me/learning/enrollments/{id}/progress`: upsert a lesson's completion and last playback position.
- `GET /api/v1/me/learning/enrollments/{id}/progress`: progress rows ordered by latest update.

## Data ownership and rules
- `LEARNING_ENROLLMENTS` is unique by OIDC subject and course ID; each enrollment has an optimistic-lock version.
- `LEARNING_LESSON_PROGRESS` is unique by enrollment and lesson ID and stores completion plus resume position in seconds.
- Course and lesson identifiers are references only. No Catalog or Content entity/repository is imported into this module.
- All learner reads and writes are scoped by JWT subject. IDs supplied by clients cannot select another learner's enrollment.
- Cancellation is idempotent for already-cancelled enrollments. Completed enrollments cannot be cancelled; cancelled enrollments cannot record further lesson progress.

## Follow-up boundaries
Lesson existence, lesson ordering, and course completion rules require a public Content/Catalog lesson contract. Until that contract exists, lesson IDs are opaque references and the current completion flag is learner-reported. A lesson completion flag does not complete the entire enrollment. Enrollment status remains ACTIVE until a future completion policy can verify all required lessons through the Content contract. A later increment should validate lesson membership, compute course completion from required lessons, and add audit/outbox events. Oracle migration is forward-only and uses V3 in the shared migration namespace.
