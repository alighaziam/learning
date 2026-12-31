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

## PDF lesson videos

Teachers and learners can import a PDF of up to 10 pages and 10 MB, enter a
scenario, import a UTF-8 TXT file of up to 3,000 characters, or provide audio
without text. When audio is the only input, the server transcribes Persian speech
locally before selecting an illustration; the user should review the approximate
transcript and regenerate the video if necessary. A scanned PDF requires audio or
manually entered text because it is not OCRed.
The server renders its pages and extracts text. Scenario headings can be split
into editable scenes (up to 20); teachers should review suggested narration,
remove production notes, and optionally provide an image for each scene. The
browser creates a portrait WebM with an uploaded or recorded audio track. An
audio file can instead be supplied for every scene; these tracks are timed to
their respective scenes. If no scene image is supplied, a lightweight animated
illustration is chosen from a small set of educational images for mathematics,
or drawn locally using a keyword-selected theme. These are reusable assets and
procedural artwork, not newly generated images for arbitrary descriptions.
Captions are revealed gradually; their timing is approximate.

An optional Python diffusion model can generate a new image for an editable
scene using the "ساخت تصویر صحنه" button. On Windows, run
`powershell -ExecutionPolicy Bypass -File infra/lesson-voice/install-image.ps1`
after the voice installer. It downloads approximately 1.7 GB of pinned
`nota-ai/bk-sdm-tiny` weights and its safety checker into `tmp/lesson-image`.
Inference runs locally on CPU and may take many minutes and substantial memory.
The model is English-oriented: Persian descriptions are mapped through a small
keyword list rather than translated fully, and English image descriptions can
work better. Image quality and fidelity are limited; inspect each result before
using it. Generated images are session-only and are not automatically saved to
the project. See the model card and license before deployment.
PDF pages, scene edits and scene
images are held only in the current browser session; select and edit them again
after reopening a project. Scanned PDFs are not OCRed and extracted text can be
incomplete or reordered. Timing with a single uploaded track is approximate.

If no audio is supplied, the backend can generate WAV narration. Scene narration
is generated separately to align with each scene.
The optional local Python voice engine uses the Apache-2.0 `oddadmix/tiny-voca-persian`
model and MIT `mehdi-hf/persian-g2p-tiny` pronunciation model. It offers male
and female voices; the child option is a pitch-shifted female voice, not a
separately trained child voice. The backend expects `.venv-lesson-voice` and
the model files under `tmp/lesson-voice` in the project root; the Java properties
`lesson.voice.python` and `lesson.voice.script` can override executable and
script paths. The Python script uses the project-relative model directories.
On Windows, run `powershell -ExecutionPolicy Bypass -File infra/lesson-voice/install.ps1`
from the project root to install the dependencies and pinned model revisions.
Start the backend from the project root or set the Java properties above.
No external speech service is used during synthesis. On Windows, a System.Speech
Persian voice is a fallback only when no specific voice was requested and the
Python executable is absent. If the selected engine is unavailable, upload or
record audio. Browser speech preview is separate and is not recorded into video.

The optional `Charon` voice uses Google's Gemini API through `google-genai`,
not the local voice model. Set `GEMINI_API_KEY` in the backend environment and
restart it to enable this option. Scene text is sent to Google when Charon is
selected, and service availability, quotas, pricing and Persian voice quality
depend on the account and model. `PROUZAL_CHARON_MODEL` can override the model.

Audio-only transcription uses the MIT `Systran/faster-whisper-tiny` model on CPU
via `faster-whisper`. The installer downloads a pinned revision into
`tmp/lesson-voice/asr`; `lesson.transcribe.script` overrides the script path.
It accepts audio up to 10 MB and five minutes, and rejects transcripts longer
than 3,000 characters. Recognition may be inaccurate, especially with noise,
and timing with the original audio remains approximate. No external service is
contacted during transcription.

Ordinary lesson text is divided locally into short editable scenes by
`infra/lesson-voice/plan_scenes.py`; the original text is retained. The browser
still renders the project's WebM video. A separate experimental Python/FFmpeg
renderer can create a simple MP4 from a UTF-8 text file and an existing audio
file using `python infra/lesson-voice/render_video.py --text-file lesson.txt
--audio lesson.wav --output lesson.mp4`. It requires FFmpeg, ffprobe and a font
(on Windows, Tahoma by default; override with `--font`). Its graphics are simple
templates, not generated story images. A single audio track is divided among
scenes by text length, so timing is approximate.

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
