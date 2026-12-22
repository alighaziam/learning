# API and UI standards: search, pagination, and CRUD

This document is the required baseline for every Prouzal module that exposes a collection or a manageable business resource. It is a design and implementation contract; a capability is not considered implemented merely because it is documented here.

## 1. Collection endpoints

Every list endpoint must use server-side pagination. Do not load an entire collection into Angular and paginate it in the browser.

Recommended contract:

- `page`: zero-based page index, default `0`.
- `size`: default `20`, bounded by a documented maximum (normally `100`).
- `sort`: allow-listed property and direction; never pass arbitrary entity paths from clients.
- `q`: optional normalized free-text query.
- Resource-specific filters: explicit typed query parameters (status, category, owner, date range, etc.).

Responses should expose `content`, `page`, `size`, `totalElements`, `totalPages`, `first`, and `last`. Use a stable secondary sort (normally the identifier) to avoid records moving unpredictably between pages.

## 2. Search and filtering

- Search must execute in the database, not against a client-side collection.
- Use Spring Data JPA `Specification` for composable filters when the persistence model is JPA.
- Trim and normalize input; escape LIKE wildcards when they are intended as literal characters.
- Combine filters with AND; combine fields within a text-search group with OR.
- Define which fields are searchable for each resource. Do not expose sensitive fields through generic search.
- Validate date ranges, enum values, page size, and sort fields.
- Add indexes based on actual query patterns and verify expensive queries with representative data.

## 3. CRUD and lifecycle policy

For each resource, explicitly define which operations are supported:

| Operation | Required decision |
|---|---|
| Create | Request DTO, validation, authorization, duplicate/idempotency policy |
| Read | List and detail endpoints; response DTOs only |
| Update | Allowed fields, optimistic locking where concurrent edits matter |
| Delete | Physical delete, soft delete, archive, deactivate, or prohibited |

CRUD is not blindly universal. Financial records, audit events, published course content, and identity accounts may be immutable, archived, or deactivated instead of physically deleted. The resource owner must document the lifecycle policy.

Never expose JPA entities directly from controllers. Use request/response DTOs and explicit mapping. Enforce business invariants in the application/domain layer, not only in Angular.

## 4. Security, validation, and audit

- Protect every operation with server-side role/permission checks.
- Apply ownership/tenant scoping in queries; never rely on UI hiding controls.
- Validate input with Bean Validation and return consistent Problem Details (RFC 9457) errors.
- Record actor, action, target, timestamp, and relevant before/after values for sensitive administrative changes.
- Avoid logging secrets, tokens, or unnecessary personal data.
- Make retryable create/update commands idempotent where duplicate submissions can cause harm.

## 5. Angular page contract

Every collection page should provide, where applicable:

- Server-backed search with debounce and cancellation of stale requests.
- Filter controls, clear-filters action, and visible active-filter state.
- Server-side pagination and allow-listed sorting.
- Loading, empty, error, and retry states.
- Permission-aware actions, while treating backend authorization as authoritative.
- Detail view and create/edit forms where the resource lifecycle permits them.
- Confirmation for destructive actions and clear success/error feedback.
- Responsive accessible table/card presentation and RTL support.

Changing search/filter/sort resets the page index to zero. Preserve filters when moving between pages. Do not issue a request for every keystroke; debounce text input.

## 6. Testing baseline

For each resource endpoint, add tests for:

- Default and custom pagination, page boundaries, maximum size, and stable sorting.
- Search normalization, wildcard escaping, and combined filters.
- Create/update validation and duplicate/conflict behavior.
- Read authorization and cross-user/tenant isolation.
- Delete/archive/deactivate lifecycle rules.
- Audit events for sensitive operations.
- Controller/API serialization and consistent error responses.

Use repository/database integration tests for Specifications and pagination semantics; mocked service tests alone do not prove generated SQL behavior.

## 7. Delivery checklist

A module is not marked complete until its resource matrix is documented and the applicable items above are implemented and tested. The module owner must state explicitly when an operation is intentionally unsupported and why.

Initial scope: Users currently has an initial server-side admin search, status filter, and pagination implementation. Other modules must adopt this standard as their resource APIs and Angular pages are built; they are not represented as complete today.
