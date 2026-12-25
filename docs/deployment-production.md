# Production deployment configuration

The default configuration and `infra/docker-compose.yml` are for local development. The Compose Keycloak service intentionally uses `start-dev`; it is not a production identity deployment.

## Activate the production profile

Run the application with `SPRING_PROFILES_ACTIVE=prod`. The `application-prod.yml` profile deliberately removes local-development fallbacks for infrastructure, OIDC, CORS, the Keycloak service client, LiveKit, and object storage. The application should fail during configuration binding/startup when a required value is missing.

Required environment variables:

| Variable | Purpose |
| --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Production Oracle connection |
| `REDIS_HOST`, `REDIS_PASSWORD` | Redis connection and authentication |
| `RABBITMQ_HOST`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | RabbitMQ connection |
| `OIDC_ISSUER_URI` | Public HTTPS issuer URL matching the access-token `iss` claim |
| `PROUZAL_CORS_ALLOWED_ORIGINS` | Comma-separated exact browser origins; no wildcard |
| `KEYCLOAK_ADMIN_URL` | Keycloak service/admin API base URL |
| `KEYCLOAK_SERVICE_CLIENT_ID`, `KEYCLOAK_SERVICE_CLIENT_SECRET` | Confidential service client credentials |
| `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET` | Production LiveKit endpoint and credentials |
| `PROUZAL_MEDIA_S3_ENDPOINT`, `PROUZAL_MEDIA_S3_BUCKET` | S3-compatible object storage |
| `PROUZAL_MEDIA_S3_ACCESS_KEY`, `PROUZAL_MEDIA_S3_SECRET_KEY` | Object storage credentials |

Optional values include the port overrides, SMTP settings, S3 region/prefix/path-style setting, and Keycloak realm name. Supply secrets through the deployment platform's secret manager, never commit them to the repository or bake them into container images.

## Infrastructure requirements before public traffic

1. Deploy Keycloak in production mode behind HTTPS with a persistent database, stable public hostname, correct proxy/hostname settings, brute-force protection, and a recovery-tested administrator process. Do not use the development realm import or the local bootstrap password for production.
2. Configure the public OIDC issuer exactly as emitted in JWTs. Register the production Angular redirect and post-logout URLs and allowed web origin in the Keycloak client. Keep Authorization Code + PKCE (S256); do not enable Direct Access Grants for the browser client.
3. Terminate TLS at a trusted ingress/reverse proxy, configure forwarded headers only from trusted proxies, and set exact CORS origins. Do not expose Oracle, Redis, RabbitMQ, MinIO/S3 administration, or Keycloak administration ports publicly.
4. Use managed/persistent Oracle, Redis, RabbitMQ and S3-compatible storage with encryption, least-privilege credentials, network restrictions, monitoring, and tested backups.
5. Configure SMTP credentials and sender identity if email delivery is enabled. Deploy LiveKit with production URLs, generated secrets, and network/media port configuration; the local `--dev` LiveKit service is not production-ready.
6. Before go-live, run browser-based login/logout and role authorization tests against the deployed identity provider, verify object upload/download access policies, exercise payment provider callbacks, and complete backup/restore, load, alerting, and incident-recovery drills.

This profile is a fail-closed configuration baseline, not evidence that production infrastructure has been deployed or independently penetration-tested.
