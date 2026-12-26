# Catalog module

## Initial resource: Course

The Catalog bounded context owns course metadata. Course content, lessons, enrollment, learning progress, assessment attempts, and billing remain in their respective bounded contexts and must not be stored here.

### Management API

All endpoints require the `ADMIN` role.

| Method | Endpoint | Behavior |
|---|---|---|
| GET | `/api/v1/admin/catalog/courses` | Server-side search, filters, pagination and sorting |
| GET | `/api/v1/admin/catalog/courses/{id}` | Course details |
| POST | `/api/v1/admin/catalog/courses` | Create a draft course |
| PUT | `/api/v1/admin/catalog/courses/{id}` | Update course metadata |
| PATCH | `/api/v1/admin/catalog/courses/{id}/status` | Change lifecycle state |
| DELETE | `/api/v1/admin/catalog/courses/{id}` | Archive; never physically delete |

List query parameters: `q`, `status`, `page` (zero-based), `size` (1–100), `sort` (title, slug, status, createdAt, updatedAt), and `direction` (ASC/DESC). Results are sorted with ID as a stable tie-breaker.

### Published catalog

The read-only learner-facing catalog is available without an authenticated session:

- GET `/api/v1/catalog/courses?q=&page=0&size=20`: published courses only, with bounded search and server-side pagination (maximum 100).
- GET `/api/v1/catalog/courses/{id}`: details for a published course only. Draft and archived courses return 404.

The anonymous security exception is restricted to this exact catalog API namespace. Enrollment remains authenticated and learner-only through `POST /api/v1/me/learning/enrollments?courseId={id}`; the Learning module rechecks publication and derives the learner identity from the validated OIDC token. The Angular `/catalog` page uses these APIs and never exposes draft or archived records.

### Lifecycle

New courses start as `DRAFT`. They may be published or archived. Archived courses cannot be edited or reactivated. Deletion is a soft lifecycle operation and preserves referential history.

Slug is unique. The database constraint is authoritative; application pre-checks provide a friendly conflict response but do not replace handling of concurrent uniqueness conflicts.

### Persistence

The module owns `CATALOG_COURSES` and its Flyway migration. Entity versioning is enabled for optimistic locking. API contracts use DTOs; persistence entities are never serialized.

### Current limitations

- Course metadata authoring, lifecycle management, public published-course browsing, and Angular administration screens are implemented.
- Lesson authoring and media management belong to the Content module and are documented separately.
- Course change events are written through the transactional outbox.
- Oracle migration and database-backed Specification filtering tests remain part of the backend CI verification.
