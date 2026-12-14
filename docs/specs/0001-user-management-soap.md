# 0001 — User management over SOAP

- **Status:** Draft
- **Roadmap item:** 0b-1 (docs/implementation-roadmap.md)
- **Branch:** feature/0001-user-management-soap
- **Author:** Manolis Messalas
- **Last updated:** 2026-09-30

## 1. Context

CLAUDE.md requires every operation to be exposed on both REST and SOAP through
the same service method. The doc audit found that `UserService`
(`createUser` / `getAllUsers` / `deleteUser`) is REST-only via
`UserRESTController`. Author, Book and Borrow are already symmetric; User is the
remaining gap. The audit also found that `RateLimitFilter` throttles writes only
on `/api/rest/**`, so SOAP writes bypass rate limiting. Both are REST/SOAP
parity gaps and are closed together here.

## 2. Scope

**In scope**
- SOAP operations for create, list and delete user, delegating to `UserService`.
- Rate limiting for SOAP write operations, matching the REST limit.

**Out of scope**
- Roles/permissions beyond the existing single `ADMIN` role (Security.md §2a).
- Password change / update-user operation (neither protocol has it today).
- Frontend changes (no user-management UI exists).

## 3. Requirements

| ID | Requirement | Protocol |
|----|-------------|----------|
| R1 | WHEN a valid `CreateUserRequest` with a new `idempotencyKey` is sent with a valid bearer JWT, THE SYSTEM SHALL create the user via `UserService` and return the created user without the password. | SOAP |
| R2 | WHEN `CreateUserRequest` has no `idempotencyKey`, THE SYSTEM SHALL return a `CLIENT` SOAP fault and create nothing. | SOAP |
| R3 | WHEN `CreateUserRequest` reuses an `idempotencyKey`, THE SYSTEM SHALL return a `CLIENT` SOAP fault and create nothing. | SOAP |
| R4 | WHEN `CreateUserRequest` names a username that already exists, THE SYSTEM SHALL return a `CLIENT` SOAP fault and release the idempotency key. | SOAP |
| R5 | WHEN a valid `GetUsersRequest` is sent, THE SYSTEM SHALL return all users, and no response element SHALL contain a password or password hash. | SOAP |
| R6 | WHEN a valid `DeleteUserRequest` names an existing user, THE SYSTEM SHALL delete it via `UserService`. | SOAP |
| R7 | WHEN `DeleteUserRequest` names an unknown user, THE SYSTEM SHALL return a `CLIENT` SOAP fault. | SOAP |
| R8 | WHEN any user SOAP operation is called without a valid bearer JWT, THE SYSTEM SHALL reject it (same behaviour as other `/api/ws` operations). | SOAP |
| R9 | The REST user endpoints SHALL keep their current behaviour (regression). | REST |
| R10 | WHEN SOAP write requests from one IP exceed 20 per minute, THE SYSTEM SHALL reject further requests with HTTP 429 and `Retry-After`, matching the REST write limit. | SOAP |

### Non-functional requirements

| ID | Requirement |
|----|-------------|
| N1 | No business logic in `UserSOAPController`; it validates, delegates and maps errors only. |
| N2 | Passwords are BCrypt-hashed via the existing `UserService.saveUser()` path; SOAP never bypasses it. |
| N3 | XSD uses the existing namespace `http://spring.io/guides/gs-producing-web-service`. |

## 4. Design

### API contract

- **XSD** `src/main/resources/xsd/user.xsd` (or added to `bookshelf.xsd`, see Q2):
  - `User { id, username }` (no password field in the response type).
  - `CreateUserRequest { idempotencyKey?, username, password }` → `CreateUserResponse { user }`
  - `GetUsersRequest {}` → `GetUsersResponse { user* }`
  - `DeleteUserRequest { id }` → `DeleteUserResponse { success }`
- **REST**: unchanged.

### Components

- `api/soap/UserSOAPController.java`: mirrors `AuthorSOAPController`, including
  the idempotency guard and `deleteKey()` on failure.
- `RateLimitFilter`: extend write detection to SOAP. A SOAP request is always
  `POST /api/ws`, so HTTP method alone cannot tell reads from writes (see Q3).
- New exception for duplicate username, if none exists, annotated
  `@SoapFault(faultCode = FaultCode.CLIENT)` and mapped to 409 in `RESTExceptionHandler`.

### Data

No schema change.

### Error mapping

| Condition | REST (existing) | SOAP |
|-----------|-----------------|------|
| Missing idempotency key | (see Q4) | CLIENT fault |
| Duplicate idempotency key | (see Q4) | CLIENT fault |
| Username exists | verify current | CLIENT fault |
| User not found | 404 | CLIENT fault |
| No/invalid JWT | 401 | rejected by chain 2 |
| Rate limit exceeded | 429 | 429 |

### Alternatives considered

- **Exempt users from the parity invariant** (admin-only, internal). Rejected:
  the project's thesis is protocol symmetry, and an exception weakens the rule
  that makes the architecture interesting.
- **Rate-limit all SOAP POSTs as writes.** Simple, but throttles reads too. Kept
  as fallback if payload inspection proves too costly (Q3).

## 5. Tasks

- [ ] T1 Resolve open questions; update this spec; get approval.
- [ ] T2 Write `UserSOAPIT` covering R1–R8 (failing).
- [ ] T3 Add XSD elements; `./mvnw clean compile`.
- [ ] T4 Implement `UserSOAPController` until T2 passes.
- [ ] T5 Add/confirm REST regression tests for R9.
- [ ] T6 Write rate-limit test for R10 (failing); extend `RateLimitFilter`.
- [ ] T7 `./mvnw verify` green.
- [ ] T8 Update docs (section 7).

## 6. Verification

| Requirement | Test class / method |
|-------------|---------------------|
| R1–R8 | `integration/UserSOAPIT` |
| R9 | existing/new `UserRestIT` |
| R10 | `RateLimitFilterTest` / `RateLimitSOAPIT` |

## 7. Docs to update on completion

- [ ] docs/Architecture.md — API layer (add `UserSOAPController`), file tree
- [ ] docs/Security.md — §1a rate limiting (SOAP writes covered)
- [ ] docs/implementation-roadmap.md — remove 0b-1
- [ ] README.md — no change

## 8. Open questions

- Q1: Should user operations be restricted to `ADMIN`? Today there is a single role, so any authenticated user is effectively admin. Keep as-is (and note it), or add a check now?
- Q2: Separate `user.xsd` or add to `bookshelf.xsd`? Follow whatever Author/Book do.
- Q3: How should `RateLimitFilter` recognise SOAP writes: by inspecting the payload root element (e.g. `Create*`, `Update*`, `Delete*`, `Borrow*`), or by treating every SOAP POST as a write?
- Q4: Does `POST` on `UserRESTController` currently require an `Idempotency-Key`? If not, the CLAUDE.md invariant is violated on REST too, and this spec should add it (with the same error mapping).

## 9. Implementation notes

(empty while Draft)
