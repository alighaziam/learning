# Prouzal

Prouzal is an online learning platform built with Java, Spring Boot and Angular.

## Architecture

The backend starts as a **Modular Monolith** with explicit business-module
boundaries. See [ADR-0001](docs/adr/0001-modular-monolith.md).

## Technology baseline

- Java 25 and Spring Boot 4.2.1
- Maven multi-module build
- Oracle + Flyway
- Spring Security + OAuth2/OIDC
- Redis and RabbitMQ
- Angular (frontend phase)

## Backend modules

| Module | Responsibility |
|---|---|
| `prouzal-kernel` | Minimal shared technical primitives |
| `prouzal-identity` | Identity provider integration and principal mapping |
| `prouzal-users` | User profiles and account-facing data |
| `prouzal-catalog` | Course discovery and catalog |
| `prouzal-learning` | Enrolment and learning progress |
| `prouzal-content` | Lessons and learning assets |
| `prouzal-assessment` | Quizzes, assignments and evaluation |
| `prouzal-billing` | Plans, orders and payments |
| `prouzal-notification` | Email and in-app notifications |
| `prouzal-analytics` | Reporting and learning analytics |
| `prouzal-app` | Composition root and deployable application |

Modules must not access another module's repositories or tables directly.
Cross-module interaction goes through published application interfaces or
integration events.

## Implemented vertical slice

The first backend slice includes OIDC JWT validation, automatic local profile
provisioning, self-service display-name updates, ADMIN-only user search/detail
and account activation/suspension APIs. See
[Identity and Users API documentation](docs/identity-and-users.md).

## Local infrastructure

Copy `.env.example` to `.env`, replace all placeholder passwords, then follow
[the local infrastructure guide](infra/README.md). The Compose stack includes
Oracle Free, Redis, RabbitMQ and a local-only Keycloak development server.

## Build

Requires JDK 25 and Maven 3.9+:

```bash
mvn --batch-mode verify
```

The GitHub Actions workflow runs the same Maven verification on pushes and pull
requests. A green workflow is required before merging the foundation branch.
