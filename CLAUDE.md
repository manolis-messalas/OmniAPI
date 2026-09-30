# OmniAPI

One service layer exposed through multiple API paradigms (REST + SOAP today;
GraphQL/gRPC/WebSockets planned). Spring Boot 3.5.8 / Java 23 backend,
React 18 + Vite frontend in `frontend/`. Package: `com.messalas.omniapi`.

## Commands
All `mvnw` commands run from `backend/` (that's where the wrapper and `pom.xml` live, not the repo root).
- Backend unit tests: `cd backend && ./mvnw test`
- Full verification (unit + IT + JaCoCo ≥80%): `cd backend && ./mvnw verify`
- Regenerate SOAP classes after XSD changes: `cd backend && ./mvnw clean compile`
- Run: `cd backend && ./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.profiles.active=h2"`
- Frontend: `cd frontend && npm run build`

## Invariants (never break)
- Business logic lives ONLY in `service/`. Controllers: validate, delegate, map errors.
- Every new operation is exposed on BOTH REST and SOAP, calling the same service method.
- Services return DTOs via MapStruct mappers; entities never leave the service layer.
- Non-idempotent POSTs require an idempotency key (see docs/Architecture.md, "Idempotency Keys").
- Updates carry `version` (optimistic locking) → conflict = 409 / SOAP CLIENT fault.
- Never edit `target/generated-sources/`. Never commit `.env` or keystores.

## Definition of done
1. Unit tests + integration tests (REST and SOAP) for the change
2. `./mvnw verify` passes; frontend builds if touched
3. Docs updated per the rules below

## Doc rules
- `docs/Architecture.md` = implemented and verified only.
- `docs/implementation-roadmap.md` = planned only.
- When a roadmap item ships, move it to Architecture.md only after checking the source.
- Each fact has one owner doc. Other docs link to it; they never restate it.

## Read before working on…
- Security, auth, filter chains → docs/Security.md
- A specific feature → the matching section in docs/Architecture.md (e.g. "Idempotency Keys", "Optimistic Locking", "Book Borrowing")
- Next planned work → docs/implementation-roadmap.md

## Pitfalls
- `/api/ws` is served by Spring-WS's MessageDispatcherServlet: security matchers must
  use explicit AntPathRequestMatcher, not the MVC-aware default.
- `user` is a reserved word in Postgres (table is `app_user`).
- Escape `$` in `.env` values.