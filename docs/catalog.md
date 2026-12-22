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

### Lifecycle

New courses start as `DRAFT`. They may be published or archived. Archived courses cannot be edited or reactivated. Deletion is a soft lifecycle operation and preserves referential history.

Slug is unique. The database constraint is authoritative; application pre-checks provide a friendly conflict response but do not replace handling of concurrent uniqueness conflicts.

### Persistence

The module owns `CATALOG_COURSES` and its Flyway migration. Entity versioning is enabled for optimistic locking. API contracts use DTOs; persistence entities are never serialized.

### Current limitations

- Course authoring/content and public catalog browsing are not implemented.
- Audit event persistence for course changes is pending.
- A database-backed integration test for Specification filtering and Oracle migration execution is pending.
- Angular management screens are not implemented yet.
