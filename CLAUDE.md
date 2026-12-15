# OmniAPI

One service layer exposed through multiple API paradigms (REST + SOAP today;
GraphQL/gRPC/WebSockets planned). Spring Boot 3.5.8 / Java 23 backend,
React 18 + Vite frontend in `frontend/`. Package: `com.messalas.omniapi`.

## How work happens here (spec-driven)
- Every change larger than a bug fix starts as a spec in `docs/specs/`
  (see docs/specs/README.md). No spec, no implementation.
- Never implement a spec whose Status is not `Approved`.
- Never set a spec to `Approved` or `Done` yourself; only the human does.
- If the code makes the approved design wrong or impossible, stop and propose
  a spec change. Do not silently deviate.
- Commands: `/spec` drafts a spec, `/implement-spec` implements one,
  `/audit-docs` checks docs and specs against the code.

## Commands
- Backend unit tests: `./mvnw test`
- Full verification (unit + IT + JaCoCo ≥80%): `./mvnw verify`
- Regenerate SOAP classes after XSD changes: `./mvnw clean compile`
- Run: `./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.profiles.active=h2"`
- Frontend: `cd frontend && npm run build`

## Invariants (never break)
- Business logic lives ONLY in `service/`. Controllers: validate, delegate, map errors.
- Every new operation is exposed on BOTH REST and SOAP, calling the same service method.
- Services return DTOs via MapStruct mappers; entities never leave the service layer.
- Non-idempotent POSTs require an idempotency key (see docs/Architecture.md, "Idempotency Keys").
- Updates carry `version` (optimistic locking) → conflict = 409 / SOAP CLIENT fault.
- Never edit `target/generated-sources/`. Never commit `.env` or keystores.

## Definition of done
1. Every requirement in the spec has a test whose @DisplayName starts with its ID
2. Unit tests + integration tests (REST and SOAP) for the change
3. `./mvnw verify` passes; frontend builds if touched
4. Docs updated per the spec's checklist and the rules below
5. Jira board (project KAN, "OmniAPI") updated via the Atlassian MCP: see "Jira board" below

## Jira board
- Project key `KAN`; epics group the v1.0 work, tasks link to their spec.
- Keep the board in sync with the repo: when a spec is drafted, approved, implemented
  or dropped, or the roadmap changes, update the matching Jira issue(s) in the same change
  (status, description, spec link; create a task for new roadmap items).
- Status follows the spec lifecycle; only the human moves a spec to `Approved`/`Done`,
  so only transition the Jira issue to Done once the human has marked the spec `Done`.
- Roadmap and Jira must agree: when removing or adding a roadmap item, do the same in Jira.
- Description edits go through `editJiraIssue` with `fields: [{"name":"Description","value":"..."}]`.
  The MCP cannot delete issues; tell the user to delete them in the Jira UI.

## Doc rules
- `docs/specs/` = what a change must do (the contract, kept as a decision record).
- `docs/Architecture.md` = implemented and verified only.
- `docs/implementation-roadmap.md` = planned only; items link to their spec.
- When a spec ships, describe the result in Architecture.md only after checking the source.
- Each fact has one owner doc. Other docs link to it; they never restate it.

## Read before working on…
- Any change → its spec in docs/specs/
- Security, auth, filter chains → docs/Security.md
- A specific feature → the matching section in docs/Architecture.md (e.g. "Idempotency Keys", "Optimistic Locking", "Book Borrowing")
- Next planned work → docs/implementation-roadmap.md

## Pitfalls
- `/api/ws` is served by Spring-WS's MessageDispatcherServlet: security matchers must
  use explicit AntPathRequestMatcher, not the MVC-aware default.
- `user` is a reserved word in Postgres (table is `app_user`).
- Escape `$` in `.env` values.
