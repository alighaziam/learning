# Prouzal

Prouzal is an online learning platform built with Java, Spring Boot and Angular.

## Architecture

The project starts as a modular monolith with explicit business-module boundaries.
See [ADR-0001](docs/adr/0001-modular-monolith.md) for the architecture baseline.

## Backend baseline

- Java 25
- Spring Boot 4.2.1
- Maven multi-module build
- Oracle with Flyway-managed migrations (planned)
- Spring Security and external OIDC identity provider (planned)
- Redis and RabbitMQ integration (planned)

## Repository layout

- `prouzal-kernel`: minimal shared technical primitives
- `prouzal-app`: application composition root and initial runtime

Further business modules and the Angular frontend will be introduced in tested
vertical slices. Infrastructure services are documented separately before
being enabled by default.
