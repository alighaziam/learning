# Content module

The Content bounded context owns lesson authoring and publication. It does not own courses; the application layer uses the CourseLookup port, implemented by the app composition root through Catalog.

## Admin lesson API

All endpoints require the ADMIN role:

- GET /api/v1/admin/courses/{courseId}/lessons: server-side pagination, text search, status filter and allow-listed sort.
- GET /api/v1/admin/courses/{courseId}/lessons/{id}: lesson details scoped to the course.
- POST /api/v1/admin/courses/{courseId}/lessons: create a DRAFT lesson.
- PUT /api/v1/admin/courses/{courseId}/lessons/{id}: update a non-archived lesson.
- PATCH /api/v1/admin/courses/{courseId}/lessons/{id}/status?status=PUBLISHED: change lifecycle state.
- DELETE /api/v1/admin/courses/{courseId}/lessons/{id}: archive; no physical deletion.
- GET /api/v1/admin/courses/{courseId}/lessons/{lessonId}/media: list uploaded lesson media.
- POST /api/v1/admin/courses/{courseId}/lessons/{lessonId}/media: upload JPEG, PNG, MP4 or WebM (maximum 100 MB).
- GET /api/v1/admin/courses/{courseId}/lessons/{lessonId}/media/{name}: read a media file.

Search uses escaped literal matching over title and slug. Pagination is server-side (default 20, maximum 100) and sorting has an ID tie-breaker. Lesson slug and order are unique within a course.

## Learner lesson delivery

An authenticated learner can read published lessons only when the course is published and the learner has a non-cancelled enrollment:

- GET /api/v1/me/courses/{courseId}/lessons?q=&page=0&size=20: published lesson content, with database-side title/slug search and server-side pagination (maximum 100). Results are ordered by lesson order and ID.
- GET /api/v1/me/courses/{courseId}/lessons/{lessonId}/media: list media for a published lesson.
- GET /api/v1/me/courses/{courseId}/lessons/{lessonId}/media/{name}: stream a media file after repeating the enrollment and publication checks.

Learning owns progress records. The learner UI resumes video playback from the last saved position, saves playback position periodically and on pause, and allows a learner to mark a lesson complete.

## Media storage and security

The application exposes a LessonMediaStorage port with filesystem and S3-compatible adapters. Filesystem storage remains the default for single-instance development. Set PROUZAL_MEDIA_STORAGE=s3 to enable S3; configure endpoint, region, bucket, prefix and backend-only credentials through PROUZAL_MEDIA_S3_*. S3 keys are private and names are random UUIDs. The API validates file signatures, enforces the 100 MB upload limit, and repeats lesson publication and enrollment authorization before serving an object. S3-compatible storage allows multiple application instances to share media without sharing local disks.

Production deployment must additionally provide private bucket policies, least-privilege credentials, encryption, versioning or equivalent recovery, backups, malware scanning, lifecycle/retention rules, CDN/range-request support, and monitoring. The adapter streams objects through the application; it does not expose public URLs or presigned URLs.

Learning consumes the published-lesson lookup through an application port. Content owns lesson authoring, publication and media metadata; Learning owns enrollment and progress. Completion currently follows the Learning policy that every currently published lesson is required; optional lessons and curriculum snapshots remain separate product decisions.
