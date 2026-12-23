# ADR-0001: Architecture baseline

- Status: Accepted
- Date: 2026-12-22

## Context

Prouzal is an online learning platform expected to grow across learner, instructor,
content, assessment, billing, notification and analytics capabilities. The first
release should remain straightforward to develop and operate while preserving
clear boundaries for future extraction of independently deployable services.

## Decision

Start with a **Modular Monolith**. Each business capability owns its domain model,
application use cases, persistence adapters and database migrations. Modules
communicate through published application interfaces and domain integration
events; they must not access another module's repositories or tables directly.

Use package-by-feature with four layers where appropriate:

- `api`: REST controllers and request/response DTOs
- `application`: use cases, ports and transaction orchestration
- `domain`: business rules and domain types, independent of frameworks
- `infrastructure`: persistence, messaging and external-system adapters

Initial platform choices:

- Java 25
- Spring Boot 4.2.1 and Maven
- Oracle as the relational database, with Flyway-managed forward-only migrations
- Spring Security OAuth2/OIDC integration with an external Identity Provider
- Redis for bounded, TTL-based caching
- RabbitMQ for asynchronous integration events
- Angular for the web client
- Docker Compose for local infrastructure and GitHub Actions for CI

MapStruct is the default DTO mapper because mappings are generated at compile
time. ModelMapper is not added unless a concrete use case justifies runtime
mapping. Entities never cross the API boundary. Database schema generation is
disabled; Hibernate validates the schema managed by Flyway.

## Reliability and security constraints

- Publish integration events through a transactional outbox.
- Consumers must be idempotent and support retry/dead-letter handling.
- Redis is a cache, never the source of truth.
- Enforce authorization at the application/service boundary, not only in UI.
- Keep secrets outside source control and avoid sensitive values in logs.
- Use explicit fetch plans and avoid relying on Open Session in View.
- Store timestamps as UTC instants; represent money with decimal amounts and
  explicit currency.
- Add observability through Actuator, Micrometer and OpenTelemetry-compatible
  instrumentation.

## Consequences

This keeps the initial deployment and local development simpler than a
microservices-first design. The trade-off is that module boundaries must be
actively enforced and the first deployment scales as one application. A module
may be extracted later only when operational or organizational needs justify it.
