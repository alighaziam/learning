# Identity and user profile

## Authentication boundary

Prouzal is an OAuth 2.0 Resource Server. The external OpenID Connect provider
authenticates people and issues signed access tokens. Prouzal validates tokens
using the issuer metadata and JWKS endpoint; it does not store passwords or
implement a second login system.

Configure the issuer using:

```dotenv
OIDC_ISSUER_URI=http://localhost:8081/realms/prouzal
```

For local Keycloak, create a realm named `prouzal`, a confidential or public
client appropriate to the frontend flow, and configure standard OIDC claims
including `sub`, `email`, and `name` (or `preferred_username`). The API
accepts bearer access tokens issued by that realm.

Realm roles are mapped to Spring authorities with the `ROLE_` prefix. OAuth
scope authorities are preserved. Do not use a client secret in the Angular
browser application; use Authorization Code with PKCE for the SPA.

## Current user endpoint

`GET /api/v1/users/me`

Requires a valid bearer access token. On first successful call, the API
provisions a local profile using the token subject as the immutable external
identity key. On later calls, email and display name are synchronized from the
verified token claims.

The response contains the local profile ID, email, display name, status and
creation/update timestamps. It never returns the bearer token or credentials.

## Data ownership

The Users module owns `APP_USERS` and its Flyway migration. The external
identity subject is unique and immutable. Local user IDs are generated UUID
strings. The database schema is versioned by Flyway; Hibernate is configured
to validate rather than generate production schema.

## Test profile

The `test` Spring profile uses an isolated in-memory H2 database and disables
Flyway. It does not connect to Oracle, Redis, RabbitMQ or Keycloak. Production
and local runtime use Oracle and the configured OIDC issuer.

## Profile and administration APIs

| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| GET | `/api/v1/users/me` | Authenticated | Provision or retrieve the caller profile |
| PATCH | `/api/v1/users/me` | Authenticated | Update the caller display name |
| GET | `/api/v1/admin/users` | `ROLE_ADMIN` | Search users with server-side pagination and filters |
| GET | `/api/v1/admin/users/{id}` | `ROLE_ADMIN` | Read a user profile |
| PATCH | `/api/v1/admin/users/{id}/status` | `ROLE_ADMIN` | Activate or suspend an account |

Admin search accepts `q`, `status` (`ACTIVE` or `SUSPENDED`),
`page` (zero-based) and `size` (1–100). Text and status filters are combined
at the database layer through Spring Data JPA Specifications. The API returns
a stable page envelope with items and pagination metadata. Only the ADMIN
realm role grants access to the administrative endpoints.

The user may edit their local display name. Subsequent OIDC logins synchronize
the verified email but do not overwrite that user-managed display name.
Suspended accounts are denied access to profile provisioning and updates.
