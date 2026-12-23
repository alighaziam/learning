# Prouzal Web

Angular 20 standalone frontend for the Prouzal learning platform.

## Architecture and separation

- Independent frontend project under `frontend/prouzal-web`.
- Frontend build/runtime: Node.js and Angular CLI.
- Backend build/runtime: Java, Spring Boot and Maven in the repository root.
- The frontend communicates with the backend only through versioned HTTP REST endpoints and DTOs.
- No Java source, Maven modules, persistence entities, or server-rendered frontend files are shared with this application.
- API URL configuration and HTTP interception are isolated in `src/environments` and `src/app/core`.

## Run locally

Start the backend separately on `http://localhost:8080`, then run:

```bash
cd frontend/prouzal-web
npm install
npm start
```

Open http://localhost:4200.

## Build

```bash
npm run build
```

## Environment configuration

- Development: `src/environments/environment.ts` uses `http://localhost:8080`.
- Production: `src/environments/environment.production.ts` uses an empty base URL. The frontend expects the reverse proxy or hosting layer to route same-origin `/api/v1` requests to the backend. Do not set the base to `/api`, because API calls already include that prefix.

## Implemented UI and API integration

The Persian RTL responsive admin interface includes:

- Dashboard with API-backed counts/events where supported; unavailable metrics are not fabricated.
- Courses: list, search, status filtering, pagination, create, edit, publish/draft and archive.
- Learners: list, search, pagination, read-only details and account activation/suspension.
- Lessons: course-scoped list, search, pagination, create, edit, publish/draft and archive.
- Assessments: list, search, status filtering, pagination, create, edit, publish and archive.
- Assessment questions: list, pagination, create, edit and delete, including answer options.
- Billing: create, issue and void invoices.
- Analytics: event report for a selected date range.
- Enrollments and notifications: informational states because the current backend does not expose the required global admin list APIs.

Create/edit forms use in-app dialogs with required-field validation, duplicate-submit protection, loading state and API error feedback. Destructive or status-changing actions use confirmation dialogs.

## Authentication and deployment prerequisites

The local frontend uses an in-app password grant against Keycloak. Administrative endpoints require the `ADMIN` realm role. See `infra/README.md` for the security and service-client limitations; production authentication requires a separate security review.

Production hosting must also configure:
- A reverse proxy for same-origin `/api/v1` requests.
- The correct Keycloak issuer and browser client configuration once provided.
- HTTPS and the matching redirect/logout URLs.

## Known backend API gaps

The current backend does not expose a global administrative list API for enrollments, notifications, or invoices. The UI intentionally reports these limitations instead of showing fabricated rows. Learner create/delete and broader profile editing are also not implemented by the currently verified admin API.

## CI

The frontend CI workflow installs dependencies and runs the Angular production build. Backend CI is separate and is not modified by frontend changes.

## Tests

From the repository root, run `mvn --batch-mode verify` for backend unit and database integration tests. The database integration tests use H2; they do not verify Oracle migrations.

For browser tests, install frontend dependencies, start the Angular server and Keycloak, and run `npm run test:selenium` in another terminal. Set `SELENIUM_USERNAME` and `SELENIUM_PASSWORD` to the local test account credentials. Chrome and a compatible ChromeDriver must be available; Selenium Manager may download a driver when necessary. Set `WEB_BASE_URL` to test a different frontend address.

With the backend and frontend running, execute `npm run test:smoke` to check the health endpoint, anonymous admin access, and the frontend shell. Set `API_BASE_URL` and `WEB_BASE_URL` when using non-default addresses. Smoke tests expect the real secured backend, not the `test` Spring profile.
