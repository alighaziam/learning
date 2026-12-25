# Local infrastructure

## Start services

1. Copy .env.example to .env.
2. Replace every placeholder password with a strong local-only value.
3. Start the services from the repository root:

```bash
docker compose --env-file .env -f infra/docker-compose.yml up -d
```

## Endpoints

| Service | Local endpoint |
|---|---|
| Oracle Free | localhost:1521 |
| Redis | localhost:6379 |
| RabbitMQ AMQP | localhost:5672 |
| RabbitMQ Management | http://localhost:15672 |
| MinIO S3 API | http://localhost:9000 |
| MinIO Console | http://localhost:9001 |
| Keycloak | http://localhost:8081 |
| LiveKit signaling | ws://localhost:7880 |
| LiveKit RTC/TCP fallback | localhost:7881 |
| LiveKit media | localhost:7882/udp |

Oracle application credentials are created from ORACLE_APP_USER and
ORACLE_APP_PASSWORD. The database service is for local development only;
production Oracle licensing, topology, backup and recovery must be decided
separately. All published ports bind to 127.0.0.1.

Keycloak uses start-dev and is strictly for local development. Do not expose
this configuration to the public internet or reuse its bootstrap credentials
in production.

## Lesson media storage

Lesson media uses a storage port with two adapters:

- filesystem (default): stores under PROUZAL_MEDIA_DIRECTORY (default
  ./data/media); suitable for single-instance development.
- s3: uses any S3-compatible object store, including the local MinIO service.
  The Compose stack initializes the configured bucket on startup.

For local MinIO, set PROUZAL_MEDIA_STORAGE=s3 and use the values in .env.example.
When the backend runs directly on the host, use
PROUZAL_MEDIA_S3_ENDPOINT=http://localhost:9000. When the backend runs in the
Compose network, use http://minio:9000. The bucket must exist before the
application starts. Load the S3 settings into the backend process environment;
Compose currently provisions infrastructure services rather than the Spring
application. Access and secret keys stay on the backend and must never be
exposed to Angular.

The API enforces ADMIN-only uploads, a 100 MB size limit, content-signature
checks, randomized object names, and per-request lesson publication and
enrollment authorization. S3 objects are private; the application streams
them only after authorization. Use a dedicated least-privilege bucket identity
in production rather than MinIO root credentials.

Production operations must still provide bucket versioning or an equivalent
recovery policy, encrypted storage, lifecycle/retention rules, malware scanning,
backup verification, CDN/range-request support for large videos, and
monitoring. The S3 adapter does not enable public object access or generate
presigned URLs.

## Local sample data

node infra/seed-demo-identity.cjs previews the separate local Keycloak demo
accounts in infra/demo-identity-users.json. To create them explicitly, supply
the identity service client credentials as environment variables and run the
script with --apply. It targets only the local prouzal realm, skips existing
usernames, and assigns no passwords or roles. These login identities are separate
from the database profiles created by the SQL script below.

infra/demo-data.sql adds local sample users, courses, lessons, assessments,
questions, enrollments, invoices, notifications and analytics events. It is an
explicit, development-only script: connect SQL*Plus as the application database
user to the local PDB and run @infra/demo-data.sql. It does not run as a Flyway
migration. Re-running it skips records with the same sample IDs; existing data
is not deleted. The sample users are database profiles, not Keycloak login
accounts. Some records are not yet visible in the administration UI because
their global list APIs have not been implemented.

For local reporting examples, after the school assessment and class sample
scripts, run `infra/demo-attendance-analytics.sql` as the application database
user. It skips existing records and does not create login identities.

## Identity administration

The access-management page calls backend endpoints guarded by the ADMIN realm
role. The backend authenticates to Keycloak with a confidential service
client; its secret must never be sent to the browser. Configure
KEYCLOAK_ADMIN_URL, KEYCLOAK_REALM, KEYCLOAK_SERVICE_CLIENT_ID, and
KEYCLOAK_SERVICE_CLIENT_SECRET in the backend environment. The service client
requires service accounts enabled and realm-management permissions for user
and realm role administration. Creating realm roles requires the broad
manage-realm permission; protect and audit this service account accordingly.
Existing realms require this client to be provisioned separately. Without the
client and its permissions, the API returns service unavailable. Restart the
backend after changing its environment. COURSES_READ grants read-only access
to course catalog APIs; COURSES_WRITE grants course catalog read and write
access. Assign either role to individual users on the access-management page.
ADMIN retains all administrative access. Other administrative sections still
require ADMIN. Existing realms must have these roles created separately.
Role changes take effect when a new access token is issued; a previously issued
token remains valid until expiry, including after a role is removed.

When provisioned locally, credentials can be kept in the ignored
.env.identity file. Load those variables into the backend process on future
starts; Docker Compose does not automatically inject this file into a
separately launched backend.

## Browser authentication

The Angular application uses Keycloak's OpenID Connect Authorization Code flow
with PKCE S256 through the official `keycloak-js` adapter. The browser no
longer collects user passwords or OTP values, calls the token endpoint with a
password grant, or persists access/refresh tokens in sessionStorage. Tokens
remain in adapter memory and are refreshed through the adapter before API
requests. Keycloak hosts credential entry, MFA/OTP prompts, required actions,
and password-reset flows.

The imported local realm config disables Direct Access Grants for
`prouzal-web`. For an existing realm, update that client's settings manually:
enable Standard Flow, disable Direct Access Grants, keep PKCE method S256, and
register the exact frontend redirect URI, web origin, and post-logout redirect
URI. The local realm import sets the post-logout redirect allowlist and allows
only localhost:4200 and 127.0.0.1:4200; production deployments must register
their real HTTPS origin and callback/logout redirect URIs in Keycloak
and configure `OIDC_ISSUER_URI` to the same realm issuer. Do not use wildcard
production redirects or expose Keycloak over plain HTTP. The sample realm's
`sslRequired: none`, localhost callbacks, and Compose start-dev mode are
local-development settings only.

Existing browser sessions may need to sign in again after this migration.
The old password-grant client configuration is not compatible with this
frontend flow until Standard Flow and the registered redirect URIs are enabled.

## Online classroom (LiveKit)

The local Compose stack includes a LiveKit development server. The local
development server uses dev-mode credentials devkey / secret; these values are
intentionally insecure and must never be reused outside local development.
The browser connects to ws://localhost:7880; use a secure wss:// endpoint and
real API credentials in deployed environments.

Start the stack with the normal Compose command. Open the teacher or learner
کلاس آنلاین page, choose a class and assigned course, schedule a session as a
teacher, start it, and join from a learner account that belongs to the class.
Browser camera/microphone permissions are required. Live media uses the LiveKit
server directly; the Spring API issues room-scoped, 10-minute tokens and stores
participant join/leave events and 20-second presence heartbeats; after an
unexpected tab close, attendance duration is capped to a 30-second grace window.
The page supports screen sharing, transient live chat with teacher delete/clear
controls, a shared whiteboard with undo and PNG export, and teacher-managed
breakout rooms with server-validated learner assignments. Attendance is recorded
automatically when accumulated connection time reaches at least half the
scheduled duration, unless a classroom/course/day attendance register already
exists.

Recording/playback is deliberately not enabled until the school defines
retention, deletion, and learner/guardian consent policies. Parent observer
access also requires an approved parent-to-learner relationship model.

## Stop services

```bash
docker compose --env-file .env -f infra/docker-compose.yml down
```

Persistent named volumes are retained. To remove local data as well, review
the impact first and run docker compose --env-file .env -f infra/docker-compose.yml down -v.
