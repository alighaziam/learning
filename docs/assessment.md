# Assessment bounded context

## Scope
Assessment owns quiz definitions, question options, learner attempts, submitted answers, and automatic scoring. Course publication is validated through a read-only Catalog port. Assessment never reads Catalog tables directly.

## Admin API
- `GET /api/v1/admin/assessments`: server-side search, status filter, pagination, allow-listed sorting.
- `POST /api/v1/admin/assessments/courses/{courseId}`: create a draft assessment for a published course.
- `GET /api/v1/admin/assessments/{id}`, `PUT /api/v1/admin/assessments/{id}`: read/update draft assessment metadata.
- `POST /api/v1/admin/assessments/{id}/publish`: publish after question and option validation.
- `DELETE /api/v1/admin/assessments/{id}`: archive; no physical delete.
- Nested question endpoints support paginated read, create, update, and delete while the assessment is DRAFT.

## Learner API
- `GET /api/v1/me/assessments/courses/{courseId}`: published assessments for a course.
- `GET /api/v1/me/assessments/{id}/questions`: paginated learner-safe questions/options. Correct-answer flags are never exposed.
- `POST /api/v1/me/assessments/{id}/attempts?offeringId={offeringId}`: start an attempt; `offeringId` is optional when exactly one active classroom enrollment exists, but required when the learner has multiple active offerings for the course.
- `PUT /api/v1/me/assessments/attempts/{attemptId}/questions/{questionId}/answer`: save or replace an answer.
- `POST /api/v1/me/assessments/attempts/{attemptId}/submit`: submit and score.
- `GET /api/v1/me/assessments/attempts` and `GET /api/v1/me/assessments/attempts/{attemptId}`: current learner's attempts only.

## Rules
- New assessments are DRAFT. Only drafts can have metadata/questions changed. Published assessments can be archived but not edited.
- Question types: SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE. Each question must have positive points and at least one correct option; single-answer questions have exactly one correct option; TRUE_FALSE has exactly two options.
- Learner answers are validated against the question's actual option IDs. The backend never trusts client-provided score or correctness.
- Automatic grading awards full points only when the selected option set exactly equals the correct option set. Unanswered/incorrect questions earn zero.
- `maxAttempts=0` means unlimited attempts. Otherwise attempt creation is rejected after the limit. Attempt creation locks the assessment row while checking and consuming the limit, preventing concurrent requests from exceeding it.
- Attempt submission is idempotent. Learner ownership is enforced by OIDC subject.
- Oracle migration V5 is forward-only. H2 tests validate repository and service behavior; real Oracle deployment validation remains outstanding.


## Classroom offering attribution

Learners may list their eligible active class offerings for a course using `GET /api/v1/me/learning/offerings?courseId={courseId}`, then create an enrollment with the selected `offeringId` using `POST /api/v1/me/learning/enrollments`.

The server verifies the active offering, course match and current learner membership. The enrollment stores that immutable offering ID; subsequent assessment attempts copy it at start. Existing enrollments and attempts remain unattributed (NULL) and are not backfilled. A separate enrollment row is created for each learner/course/offering tuple; legacy NULL-offering rows remain unchanged. When a learner has multiple active class offerings for a course, the assessment start request must specify the selected `offeringId`. The learner assessment page loads eligible offerings before enabling attempt creation, automatically selects the only eligible offering, and requires an explicit class selection when more than one is available. Offering choices are limited to active offerings for which the learner already has a non-cancelled offering-specific enrollment. If offering lookup fails, the page blocks starting an attempt rather than silently recording it as a legacy attempt.

## Essay questions and manual grading

- Question type `ESSAY` stores a learner's text answer (maximum 4,000 characters) and has no answer options.
- Objective questions continue to be graded automatically. An attempt containing at least one essay question enters `AWAITING_REVIEW`; objective points are retained but no final pass/fail decision is exposed until manual grading is complete.
- A teacher can list pending reviews and open a review only within a classroom where they are an assigned teacher and the learner is a current roster member. The assessment course must also be assigned to that classroom.
- Teachers grade every essay question exactly once, with a score from zero through that question's maximum points and optional feedback. The server calculates the final score and pass decision; client-provided totals are never trusted.
- Learners can read their essay feedback only after the attempt is fully graded. Attempts awaiting review cannot be edited or submitted again.
- Oracle migration V26 adds essay answer, manual score, feedback, and attempt-state support. The migration is forward-only.
