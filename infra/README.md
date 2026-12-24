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

All published ports bind to 127.0.0.1. Oracle, Keycloak, LiveKit dev mode and
MinIO credentials are for local development only and must not be exposed or
reused in production.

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
application starts. Access and secret keys stay on the backend and must never
be exposed to Angular.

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

## Remaining local services

The local stack also includes Oracle, Redis, RabbitMQ, Keycloak and LiveKit.
Keycloak uses start-dev and is strictly for local development. Do not expose
this configuration to the public internet or reuse its bootstrap credentials
in production.

The in-app login currently uses Keycloak direct access grants. Do not use this
login flow as a production security design without reviewing interactive
authentication, required actions, password reset and OTP enrollment.

## Online classroom (LiveKit)

The local LiveKit server uses dev-mode credentials devkey / secret; these
values are intentionally insecure and must never be reused outside local
development. Use a secure wss:// endpoint and real API credentials in deployed
environments. The Spring API issues room-scoped, 10-minute tokens and stores
participant join/leave events and 20-second presence heartbeats. Recording and
parent observer access remain disabled pending approved retention, deletion,
consent and parent-to-learner relationship policies.

## Stop services

```bash
docker compose --env-file .env -f infra/docker-compose.yml down
```

Persistent named volumes are retained. To remove local data as well, review
the impact first and run docker compose ... down -v.
