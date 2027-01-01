# Security and architecture review

**Review type:** static source/configuration review of the repository.  
**Review boundary:** this document is not a penetration-test certificate or evidence of a deployed production environment.

## Controls verified in source

### Authentication and account state
- The backend is an OAuth 2.0 Resource Server and validates signed bearer JWTs against the configured OIDC issuer/JWKS.
- Realm roles are mapped to Spring Security authorities with the `ROLE_` prefix; OAuth scope authorities are retained.
- API requests require an authenticated JWT and an active local profile. A previously unseen subject is allowed through the first authenticated request so `GET /api/v1/users/me` can provision its local profile; suspended local profiles are rejected.
- The browser uses Keycloak Authorization Code with PKCE (S256). Application tokens are not persisted by the application in local storage/session storage.

### Authorization
- Administrative controllers use method-level role checks.
- Teacher classroom operations verify membership in the target classroom, and learner operations derive the learner identity from the authenticated token rather than trusting a caller-supplied learner ID.
- Guardian access is based on verified guardian-to-learner links and read-only overview APIs.
- Learner lesson/media delivery rechecks course publication, lesson publication and active enrollment before serving content.
- Public certificate verification is read-only and scoped to the verification endpoint.

### Browser/API boundary
- CORS uses an explicit configured origin list and rejects wildcard origins.
- CSRF is disabled only for `/api/**` because these APIs authenticate with explicit bearer Authorization headers and do not use browser cookies as an authentication mechanism. Do not introduce cookie-based API authentication without revisiting this policy.
- Non-API routes retain Spring Security CSRF protection.

### Audit trail and privileged operations
- Audit events are persisted through the shared `AuditService` and participate in the business transaction (`MANDATORY` propagation), so a failed mutation does not leave a success event and a failed audit write rolls back the local mutation.
- Audit events capture the actor subject, action, entity type/ID, outcome, request ID and deliberately minimized details. User emails, learner subjects, passwords, tokens, answers, feedback and uploaded content are not copied into event details.
- External identity-provider operations use separate intent/outcome audit transactions because the IdP side effect cannot participate in the local database transaction; an intent without an outcome remains detectable for reconciliation.
- Administrator audit search is protected by `ROLE_ADMIN`, supports exact filters and time ranges, and uses bounded server-side pagination with an explicit sort allow-list. The management UI does not expose audit mutation operations.
- Audited local operations include identity administration, user/course/enrollment/lesson/assessment/invoice/notification changes, teacher grading and homework review, attendance registers, online-class and breakout lifecycle, academic-year/classroom roster, class schedule, offering-teacher assignments, and guardian-link creation, consent and revocation.
- Audit details intentionally avoid learner/teacher identifiers and content payloads; actor and entity references remain available to authorized administrators for investigation.

### Files and personal data
- Lesson media uses generated UUID object names, file-signature validation, a 100 MB upload limit, no-store responses and authorization checks on upload/read.
- Homework attachments are limited to 10 MB, validated against a small extension/signature allowlist, and associated with the authenticated learner's existing submission.
- Homework attachment downloads set `Content-Disposition: attachment`, `X-Content-Type-Options: nosniff`, and `Cache-Control: no-store`.
- Analytics read models store event metadata rather than learner names, email addresses, answers or course content; learner-facing reports are scoped to the authenticated learner.
- Audit events are separate from analytics. Privileged changes are written to the audit store with request correlation and exposed through an administrator-only read API; analytics events remain optimized for aggregate reporting.
- Outbox events are written in the same transaction as the corresponding business mutation, and consumers use event IDs for idempotency.

### Architecture
- Catalog, Content, Learning, Assessment, Users, Billing, Notification and Analytics own their data and persistence.
- Cross-context lookups are represented by application ports and adapters; the application composition layer coordinates module-owned services.
- API DTOs are used at module boundaries rather than exposing persistence entities.
- Course/lesson/enrollment/assessment/invoice/notification lifecycle changes use transactional application services and outbox integration where implemented.

## Changes included with this review
- Bound administrator user-search text to 100 characters at the API validation boundary.
- Normalize OIDC email addresses with `Locale.ROOT`, avoiding locale-dependent identity data.
- Added a regression test for the bounded user-search input.

## Follow-up media-storage review

The following observations are based on the current `LessonMediaController`, `HomeworkAttachmentController`, `FileSystemLessonMediaStorage` and `S3LessonMediaStorage` implementations.

- **Upload validation is not malware scanning.** JPEG/PNG/MP4/WebM and PDF/TXT signatures/extensions reduce accidental type confusion, but do not detect malicious payloads, parser exploits or polyglot files. Keep untrusted uploads unavailable to public delivery until an approved scanner/quarantine workflow is integrated.
- **S3 encryption and privacy are deployment-enforced, not proven by this adapter.** The adapter does not explicitly request server-side encryption on each put. Production must enforce private bucket access, block public ACL/policy exposure, require encryption at rest (preferably KMS where mandated), require TLS, and scope the application's IAM role to the required bucket/prefix/actions. Verify these controls from the actual bucket/IAM configuration.
- **S3 lifecycle and recovery are external controls.** Configure versioning/retention/deletion policy, lifecycle expiry where appropriate, backup/replication and restore tests. The Java adapter alone does not establish recoverability.
- **Filesystem storage is a local-volume adapter.** The default `./data/media` path must be outside the web root, on a persistent volume with restrictive ownership/permissions, capacity monitoring and backup/restore. It is not a multi-instance shared-storage solution unless the deployment provides a safe shared filesystem.
- **Multipart limits must be enforced before controller execution.** Retain the controller-level 100 MB/10 MB checks and configure matching or lower reverse-proxy and Spring multipart request/file limits to prevent oversized request buffering before application validation.
- **Homework BLOB handling is memory-backed.** The current 10 MB cap bounds each attachment, but `MultipartFile.getBytes()` and JDBC BLOB persistence allocate the payload in application memory. Load tests must verify concurrent upload memory pressure; consider streaming/object storage if concurrency or file limits increase.
- **Media response headers should remain conservative.** Keep `nosniff` and `no-store`; do not serve uploaded HTML/SVG or arbitrary content types inline. If inline video delivery is needed, validate range-request behavior and content-type handling in the deployed browser/proxy path.

## Residual risks and production gates

These cannot be truthfully marked complete from repository-only work:

1. **Runtime identity verification:** execute browser login/logout, PKCE redirect, issuer/JWKS rotation, role mapping, suspended-user denial and session-expiry tests against the deployed production Keycloak realm.
2. **Abuse protection:** configure and verify Keycloak brute-force protections and ingress/API rate limits for authentication, search, enrollment, uploads and administrative endpoints.
3. **Audit retention and coverage:** a durable audit trail, transactional write service and administrator-only search UI/API are now implemented for the operations listed above. The school must still approve retention/archival/legal-hold periods, restrict database-level access, monitor audit-write failures, and periodically review coverage for any newly added privileged mutation. Analytics events are not a substitute for an audit log.
4. **Media safety:** integrate malware scanning/quarantine before public delivery; verify private S3 bucket policy, encryption, least-privilege credentials, object retention, backups and recovery; verify filesystem volume permissions and backup policy where filesystem storage is used.
5. **Secrets and infrastructure:** verify production secret-manager configuration, TLS termination, trusted forwarded headers, network isolation and non-public database/broker/cache/storage administration ports.
6. **Payment and notification providers:** payment settlement/webhook verification, SMS and push delivery require an explicitly selected provider, credentials, sender identity and consent policy. An invoice must never become PAID from a browser-only success response.
7. **Online-class recording:** recording remains disabled until the school approves participant consent, retention, deletion, access, guardian notice and storage policies. No recording is started or stored by the current application.
8. **Operational assurance:** run dependency vulnerability scanning, SAST/DAST, independent penetration testing, load testing, alerting, backup/restore drills and incident-recovery exercises.

## Release decision

The source contains meaningful authentication, authorization, privacy and module-boundary controls, but a repository review alone cannot certify production security. Treat the residual risks above as release gates and verify them in the target environment before public launch.
