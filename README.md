# Prouzal

Prouzal is an online learning platform built with Java 25, Spring Boot 4.2.1,
Oracle, and Angular 20. The repository contains a modular-monolith backend and
an active Angular application for learners, teachers, guardians, and
administrators.

## Architecture

The backend is a **Modular Monolith** with explicit business-module boundaries.
See [ADR-0001](docs/adr/0001-modular-monolith.md).

## Technology baseline

- Java 25 and Spring Boot 4.2.1
- Maven multi-module build
- Oracle + Flyway; Hibernate schema validation
- Spring Security + OAuth2/OIDC (Keycloak-compatible)
- Redis and RabbitMQ
- Angular 20.3.0, TypeScript 5.9
- LiveKit for online audio/video sessions

## Backend modules

| Module | Responsibility |
|---|---|
| `prouzal-kernel` | Minimal shared technical primitives |
| `prouzal-identity` | Identity provider integration and principal mapping |
| `prouzal-users` | User profiles and account-facing data |
| `prouzal-catalog` | Course discovery and catalog |
| `prouzal-learning` | Enrollment and learning progress |
| `prouzal-content` | Lessons and learning assets |
| `prouzal-assessment` | Quizzes, assignments and evaluation |
| `prouzal-billing` | Invoice lifecycle and payment integration boundary |
| `prouzal-notification` | Email and in-app notifications |
| `prouzal-analytics` | Reporting and learning analytics |
| `prouzal-app` | Composition root and deployable application |

Modules must not access another module's repositories or tables directly.
Cross-module interaction goes through published application interfaces or
integration events.

## Implemented application areas

The Angular application is an active part of the project, not a future phase.
Its routed areas include:

- Learner profile, course catalog, lessons, assessments, homework, gradebook,
  progress, certificates, attendance, and notifications.
- Teacher homework, attendance, gradebook, schedule, and online classroom.
- Academic/class management, access management, guardian portal, family links,
  analytics dashboard, and lesson studio.
- Online classroom sessions use LiveKit for real-time audio/video, with
  application-managed membership, room-token issuance, presence, and attendance.

The backend provides OIDC JWT validation, local profile provisioning,
role-scoped administration, course and lesson delivery, enrollments and progress,
assessment workflows, billing invoices, notifications, analytics, homework
attachments, and online-class session APIs. The exact production readiness of
external integrations is tracked separately; a configured provider and
production verification are required before treating an integration as live.

See [Identity and Users API documentation](docs/identity-and-users.md),
[Online Classroom](docs/online-class.md), and
[Billing integration boundary](docs/billing.md).

## Local infrastructure

Copy `.env.example` to `.env`, replace all placeholder passwords, then follow
[the local infrastructure guide](infra/README.md). The Compose stack includes
Oracle Free, Redis, RabbitMQ, MinIO, a local-only Keycloak development server,
and LiveKit.

## Build and verification

Backend requires JDK 25 and Maven 3.9+:

```bash
mvn --batch-mode verify
```

Frontend requires Node.js and npm. From the frontend application directory:

```bash
cd frontend/prouzal-web
npm ci
npm run build
npm run test:smoke
```

GitHub Actions runs the backend Maven verification and frontend build checks
on the configured branches and pull requests. A green required workflow is
needed before merging changes.
