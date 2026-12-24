# Content module

The Content bounded context owns lesson authoring and publication. It does not own courses; the application layer uses the `CourseLookup` port, implemented by the app composition root through Catalog.

## Admin lesson API

All endpoints require the ADMIN role:

- `GET /api/v1/admin/courses/{courseId}/lessons`: server-side pagination, text search, status filter and allow-listed sort.
- `GET /api/v1/admin/courses/{courseId}/lessons/{id}`: lesson details scoped to the course.
- `POST /api/v1/admin/courses/{courseId}/lessons`: create a DRAFT lesson.
- `PUT /api/v1/admin/courses/{courseId}/lessons/{id}`: update a non-archived lesson.
- `PATCH /api/v1/admin/courses/{courseId}/lessons/{id}/status?status=PUBLISHED`: change lifecycle state.
- `DELETE /api/v1/admin/courses/{courseId}/lessons/{id}`: archive; no physical deletion.
- `GET /api/v1/admin/courses/{courseId}/lessons/{lessonId}/media`: list uploaded lesson media.
- `POST /api/v1/admin/courses/{courseId}/lessons/{lessonId}/media`: upload a supported media file (JPEG, PNG, MP4 or WebM; maximum 100 MB).
- `GET /api/v1/admin/courses/{courseId}/lessons/{lessonId}/media/{name}`: read a media file.

Search uses escaped literal matching over title and slug. Pagination is server-side (default 20, maximum 100) and sorting has an ID tie-breaker. Lesson slug and order are unique within a course.

## Learner lesson delivery

An authenticated learner can read published lessons only when the course is published and the learner has a non-cancelled enrollment:

- `GET /api/v1/me/courses/{courseId}/lessons?q=&page=0&size=20`: published lesson content, with database-side title/slug search and server-side pagination (maximum 100). Results are ordered by lesson order and ID.
- `GET /api/v1/me/courses/{courseId}/lessons/{lessonId}/media`: list media for a published lesson.
- `GET /api/v1/me/courses/{courseId}/lessons/{lessonId}/media/{name}`: stream a media file after repeating the enrollment and publication checks.

Learning owns progress records. The learner UI loads progress for the selected enrollment, resumes video playback from the last saved position, saves playback position periodically and on pause, and allows a learner to mark a lesson complete. The Learning API validates that the lesson is published and belongs to the enrolled course; the client cannot select another learner's enrollment.

## Boundaries and production follow-up

Learning consumes the published-lesson lookup through an application port. Content owns lesson authoring, publication and media metadata; Learning owns enrollment and progress. The current media adapter stores files on the configured local filesystem (`prouzal.media.directory`). Production deployment must provide durable shared storage or an object-storage adapter, backups, lifecycle/retention rules, upload scanning, and CDN/range-request support for large video delivery. Completion currently follows the Learning policy that every currently published lesson is required; optional lessons and curriculum snapshots remain separate product decisions.
