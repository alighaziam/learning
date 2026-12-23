# Prouzal Web

Angular 20 standalone frontend for the Prouzal learning platform.

## Separation boundary

This application is an independent frontend project under `frontend/prouzal-web`. It does not share Maven modules, Java source, backend build files, or server-side rendering with the Spring Boot application. It communicates with backend APIs only over HTTP through the configurable API base URL.

- Frontend runtime/build: Node.js + Angular CLI.
- Backend runtime/build: Java + Spring Boot + Maven in the repository root.
- No frontend files are placed inside `prouzal-app/src/main/resources`.
- The frontend must not import backend Java classes or depend on Maven module internals.
- API integration is intentionally isolated behind HTTP clients and environment configuration.

## Run

```bash
npm install
npm start
```

Open http://localhost:4200.

## Build

```bash
npm run build
```

## Current implementation scope

The first frontend foundation provides the Persian RTL admin shell, responsive navigation, dashboard, and resource workspaces for courses, learners, lessons, enrollments, assessments, billing, analytics, and notifications.

The displayed data is clearly marked as demo data. Create/update/delete, real server-side pagination, authentication and API-backed filtering are not falsely simulated as complete. The API base URL and HTTP interceptor are in place for the next integration phase.

## Backend API boundary

Development API base URL defaults to `http://localhost:8080`; production defaults to `/api`. Change this in `src/environments` without changing backend source. The frontend should consume versioned REST DTOs only, never persistence entities.