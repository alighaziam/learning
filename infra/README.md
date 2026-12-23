# Local infrastructure

## Start services

1. Copy `.env.example` to `.env`.
2. Replace every placeholder password with a strong local-only value.
3. Start the services from the repository root:

```bash
docker compose --env-file .env -f infra/docker-compose.yml up -d
```

## Endpoints

| Service | Local endpoint |
|---|---|
| Oracle Free | `localhost:1521` |
| Redis | `localhost:6379` |
| RabbitMQ AMQP | `localhost:5672` |
| RabbitMQ Management | `http://localhost:15672` |
| Keycloak | `http://localhost:8081` |

Oracle application credentials are created from `ORACLE_APP_USER` and
`ORACLE_APP_PASSWORD`. The database service is for local development only;
production Oracle licensing, topology, backup and recovery must be decided
separately.

Keycloak uses `start-dev` and is strictly for local development. Do not expose
this configuration to the public internet or reuse its bootstrap credentials
in production.

## Stop services

```bash
docker compose --env-file .env -f infra/docker-compose.yml down
```

Persistent named volumes are retained. To remove local data as well, review
the impact first and run `docker compose --env-file .env -f infra/docker-compose.yml down -v`.
