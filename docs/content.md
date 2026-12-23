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

Search uses escaped literal matching over title and slug. Pagination is server-side (default 20, maximum 100) and sorting has an ID tie-breaker. Lesson slug and order are unique within a course.

Learning consumes the published-lesson lookup through an application port. Progress can only be recorded for a published lesson belonging to the enrolled course. The module does not expose learner-facing lesson delivery yet; content access policy, media assets, and lesson completion rules remain follow-up work.
