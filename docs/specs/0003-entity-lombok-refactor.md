# 0003 — Replace Lombok @Data with @Getter/@Setter on JPA entities

- **Status:** Draft
- **Roadmap item:** N/A (quality improvement)
- **Jira:** N/A
- **Branch:** feature/0003-entity-lombok-refactor
- **Author:** Claude
- **Last updated:** 2026-12-15

## 1. Context

JPA entities currently use Lombok `@Data`, which auto-generates `equals()`, `hashCode()`, `toString()`, and field accessors. However, Hibernate-managed entities with auto-generated `equals()`/`hashCode()` can cause issues:

- **Collection mutations:** If an entity is in a Set or Map and `hashCode()` changes (e.g., after a field mutation), Hibernate's dirty-checking can fail to track the entity properly.
- **Lazy-loading side effects:** Auto-generated `equals()` may trigger lazy-loading, leading to unexpected queries.
- **Circular references:** `@Data`'s `toString()` can cause infinite loops with bidirectional relationships.

**Best practice (Hibernate docs, Spring Data JPA guide):** Use `@Getter` / `@Setter` instead of `@Data`, or override `equals()`/`hashCode()` manually using only the entity's immutable identifier (primary key).

This spec replaces `@Data` with `@Getter` / `@Setter` on all JPA entity classes and updates the Architecture.md documentation to reflect this.

## 2. Scope

**In scope**
- Replace `@Data` with `@Getter` / `@Setter` on `AuthorEntity`, `BookEntity`, `UserEntity`, `IdempotencyKeyEntity`.
- Retain `@NoArgsConstructor` (required by JPA), `@AllArgsConstructor`, and `@Builder` (useful for tests).
- Update Architecture.md to document the convention.

**Out of scope**
- DTOs remain unchanged (non-Hibernate-managed, `@Data` + `@Builder` is safe).
- Changes to `equals()`/`hashCode()` override logic (entities do not currently override; they use Hibernate's default object identity).

## 3. Requirements

| ID | Requirement |
|----|-------------|
| R1 | EVERY JPA entity (`@Entity`) SHALL use `@Getter` and `@Setter` (not `@Data`). |
| R2 | ENTITIES SHALL retain `@NoArgsConstructor` (required by JPA for reflective instantiation). |
| R3 | ENTITIES MAY retain `@Builder` for test convenience. |
| R4 | THE refactor SHALL NOT introduce `equals()` / `hashCode()` overrides; Hibernate's default object-identity semantics are sufficient for this codebase. |
| R5 | Architecture.md SHALL document this convention in the Builder Pattern section. |

### Non-functional requirements

| ID  | Requirement |
|-----|-------------|
| N1  | No behavior change: all tests pass, same runtime semantics. |
| N2  | All 80+ integration tests (REST, SOAP, idempotency, borrowing) must pass on all profiles (H2, PostgreSQL, SQLite). |

## 4. Design

### Components

**Entities to refactor:**
- `backend/src/main/java/com/messalas/omniapi/model/entities/AuthorEntity.java`
- `backend/src/main/java/com/messalas/omniapi/model/entities/BookEntity.java`
- `backend/src/main/java/com/messalas/omniapi/model/entities/UserEntity.java`
- `backend/src/main/java/com/messalas/omniapi/model/entities/IdempotencyKeyEntity.java`

**Change pattern for each:**
```java
// Before
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FooEntity { ... }

// After
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FooEntity { ... }
```

### Documentation

Update `docs/Architecture.md`, "Builder Pattern" section to clarify:
- Entities use `@Getter` / `@Setter` (not `@Data`) to avoid Hibernate pitfalls with auto-generated `equals()`/`hashCode()`.
- DTOs continue to use `@Data` + `@Builder` (safe, since non-Hibernate-managed).
- Manual builders (e.g., `BookAuthorDTOBuilder`) are legacy; new code uses Lombok `@Builder`.

## 5. Tasks

- [ ] T1: Replace `@Data` with `@Getter` / `@Setter` on `AuthorEntity`
- [ ] T2: Replace `@Data` with `@Getter` / `@Setter` on `BookEntity`
- [ ] T3: Replace `@Data` with `@Getter` / `@Setter` on `UserEntity`
- [ ] T4: Replace `@Data` with `@Getter` / `@Setter` on `IdempotencyKeyEntity`
- [ ] T5: Run `./mvnw verify` (all profiles) to confirm no regressions
- [ ] T6: Update Architecture.md documentation (already done as part of audit fix)

## 6. Verification

| Requirement | Test class / method |
|-------------|---------------------|
| R1–R4       | `./mvnw verify` (all unit + integration tests, 80%+ coverage on all profiles) |
| R5          | Manual inspection: Architecture.md "Builder Pattern" section updated |

Commands that must pass:
```bash
cd backend
./mvnw verify                                    # H2 (default profile)
./mvnw verify -Dspring.profiles.active=postgres # PostgreSQL
./mvnw verify -Dspring.profiles.active=sqlite   # SQLite
```

Specific tests to highlight:
- `AuthorServiceTest`, `BookServiceTest`, `UserServiceTest` — entity creation/update/deletion
- `IdempotencyRestIT`, `IdempotencySOAPIT` — idempotency key table access
- `BorrowRestIT`, `BorrowSOAPIT` — book entity mutations under concurrent borrows (stress-tests hashCode stability)

## 7. Docs to update on completion

- [x] docs/Architecture.md — "Builder Pattern" section (completed during audit fix)

## 8. Open questions

None.

## 9. Implementation notes

(Leave empty until implementation begins.)
