# API and UI standards: CRUD, search, and pagination

This document is the mandatory design checklist for every new Prouzal feature and every user-facing management screen. It defines a consistent contract; it does not imply that all modules or screens already implement these capabilities.

## 1. List and search endpoints

Every collection/list screen must use server-side pagination. Do not load an entire collection into the browser and paginate locally.

- Use Spring Data `Pageable` and return a stable page response with `content`, `page`, `size`, `totalElements`, and `totalPages`.
- Apply a deterministic default sort. Add a unique tie-breaker (normally the entity ID) to avoid records moving between pages when sort values match.
- Validate page and size. Set a configurable maximum page size; never allow unbounded requests.
- Support sorting only by an explicit allow-list of fields. Reject unknown or unsafe sort properties.
- Use Spring Data JPA `Specification` for optional, combinable filters where relational querying is appropriate.
- Search must be normalized and case-insensitive where the domain permits. Escape wildcard characters when treating user input as literal text.
- Keep filters and sort parameters explicit in the API contract. Reset to the first page when filters or sort change.
- For large or rapidly changing feeds, evaluate cursor/keyset pagination instead of offset pagination.

## 2. CRUD contract

For each domain resource, explicitly define the supported operations rather than assuming that all four operations are always allowed.

- Create: validate input, enforce uniqueness and domain invariants, assign server-owned fields, and return a resource representation.
- Read: provide list and detail endpoints with DTOs only; never expose persistence entities.
- Update: define whether the operation is full replacement (PUT) or partial update (PATCH), validate state transitions, and use optimistic locking where concurrent edits are possible.
- Delete: prefer archive/soft-delete or a domain-specific deactivation when history, finance, learning progress, or auditability must be retained. Physical deletion requires an explicit retention and referential-integrity decision.
- Use HTTP status codes consistently: 201 for create, 200/204 for successful update/delete, 400 for invalid input, 403 for forbidden operations, 404 for missing resources, and 409 for conflicts.
- Make non-idempotent operations safe against retries where needed; use idempotency keys for payment/order-like commands.

## 3. Authorization, validation, and audit

- Enforce authorization in the backend, not only by hiding UI controls.
- Separate self-service permissions from administrative permissions and scope access to the owning tenant/organization where applicable.
- Validate request DTOs at the API boundary and enforce business invariants in the application/domain layer.
- Return consistent Problem Details responses (RFC 9457) without leaking internal exception details.
- Audit security-sensitive and business-critical changes with actor, action, resource, timestamp, and appropriate before/after values. Do not log secrets or sensitive tokens.
- Use optimistic locking or explicit conflict handling for concurrent updates.

## 4. Angular screen requirements

A data-management screen should provide, as applicable:

- Server-driven table with loading, empty, error, and retry states.
- Search with deliberate debounce and clear/reset behavior.
- Filter controls that compose with search and pagination.
- Sort indicators that reflect the server's current sort.
- Page navigation and page-size selection based on server metadata.
- Detail view and create/edit forms with client-side usability validation plus authoritative server validation.
- Delete/archive confirmation that explains the consequence; do not show destructive actions where the role or domain does not permit them.
- Accessible labels, keyboard operation, responsive layout, and Persian RTL support.

## 5. Domain-specific exceptions

Not every resource is ordinary CRUD:

- Identity credentials are owned by the Identity Provider; Prouzal must not expose password CRUD.
- Payments, invoices, and financial ledger entries are generally immutable after posting; use reversal/refund/adjustment commands.
- Learning progress and assessment attempts may require append-only history or controlled state transitions.
- Notifications may support read/archive operations but not arbitrary edits.
- Analytics are read-only and should use query-specific filtering and pagination where result sets are large.

Document the allowed operations and their rationale in each module's feature documentation.

## 6. Definition of done for each resource/screen

A resource is not considered complete until its applicable list, search/filter, pagination, detail, create/update, and delete/archive behavior is documented and tested. Tests must cover validation, authorization, pagination boundaries, sorting allow-lists, combined filters, empty results, and conflict/retention behavior as relevant.

The current Users module is the first partial implementation of this standard. Other modules remain pending until their APIs, tests, and Angular screens are delivered.
