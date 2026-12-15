# Architecture.md - OmniAPI Development Guide

> **Scope note:** this file describes what is **already implemented** and verified against the current codebase. For planned/aspirational work (Kubernetes, Kafka, GraphQL, gRPC, WebSockets, etc.), see [`docs/implementation-roadmap.md`](implementation-roadmap.md). Do not add 🔲/planned items here — they belong in the roadmap.

## Project Overview

**OmniAPI** is a **monorepo** with a **layered-monolith** Spring Boot 3.5.8 backend serving Books and Authors data through REST and SOAP, and a React 18 SPA in `frontend/`. The backend is organized by technical layer (`api → service → repository`) rather than by domain module. Java 23 is required.

### Core Stack
- **Framework**: Spring Boot 3.5.8 + Spring Security + Spring Data JPA
- **Databases**: H2 (in-memory development), PostgreSQL (production), SQLite (file-based fallback)
- **Code Generation**: MapStruct for DTO↔Entity mapping, JAXB2 for SOAP models from XSD
- **Testing**: JUnit 5, Mockito, Spring Boot Test with 80% JaCoCo coverage minimum
- **Build**: Maven 3.x (./mvnw wrapper)

---

## Architecture Layers

### Request Flow: Controller → Service → Repository
1. **API Layer** (`api/rest/`, `api/soap/`)
   - REST: `AuthorRESTController`, `BooksRESTController`, `UserRESTController` at `/api/rest` (e.g., GET `/api/rest/authors`)
   - SOAP: `AuthorSOAPController`, `BookSOAPController`, `UserSOAPController` at `/api/ws` with namespace `http://spring.io/guides/gs-producing-web-service`

2. **Service Layer** (`service/`)
   - `AuthorService.java`, `BookService.java`, `UserService.java` - Business logic + transactional boundaries
   - Dependency inject repositories; handle `EntityNotFoundException` at service level
   - Example: `BookService.saveBookAuthor(BookAuthorDTO)` returns void but service handles persistence

3. **Model Layer** (`model/`)
   - **Entities** (`entities/`): JPA `@Entity` classes (e.g., `AuthorEntity`, `BookEntity`) with Lombok `@Getter` / `@Setter`
   - **DTOs** (`dto/`): Data transfer objects (`AuthorDTO`, `BookDTO`, `BookAuthorDTO`) - use Lombok `@Builder` for compile-time generation
   - **Mappers** (`mappers/`): MapStruct `@Mapper` interfaces auto-generating entity↔DTO conversions
   - **Builders** (`builders/`): Manual builder classes exist for complex multi-step DTO construction (e.g., `BookAuthorDTOBuilder`); new code should use Lombok `@Builder` instead

4. **Repository Layer** (`repository/`)
   - Spring Data JPA extending `JpaRepository<Entity, Long>`
   - Example: `AuthorRepository.findById(Long)` returns `Optional<AuthorEntity>`

### Database Configuration Profiles (`backend/src/main/resources/application-*.properties`)
- **h2**: In-memory, auto-creates schema, pre-populates from `db_scripts/h2data.sql`, enables `/h2-console`
- **postgres**: External PostgreSQL (via Docker), updates existing schema via `PostgresDatabaseLoader` CommandLineRunner
- **sqlite**: File-based persistence to `omniapidb.db`, includes sample data
- **Default**: No profile defaults—must explicitly activate one via Maven `-D` flag or IDE run config

#### PostgreSQL Data Loading (Docker)
The `docker-compose.yml` includes:
1. Health check: `pg_isready -U "$POSTGRES_USER" -d "$POSTGRES_DB"` (checks container readiness)
2. Volume mount: `./src/main/resources/db_scripts/postgres:/docker-entrypoint-initdb.d:ro` (for PostgreSQL init scripts)
3. Java loader: `PostgresDatabaseLoader` executes as `CommandLineRunner` after Hibernate creates tables (Order=3)

**Execution sequence**: Container start → Health check passes → Spring boot starts → Hibernate DDL → `PostgresDatabaseLoader` inserts seed data via `BookService.saveBookAuthor()`

#### Switching Profiles
```bash
# H2 (in-memory)
./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.profiles.active=h2"

# PostgreSQL (requires: docker-compose up -d)
docker-compose up -d
./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.profiles.active=postgres"

# SQLite
./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.profiles.active=sqlite"
```

---

## Design Patterns

OmniAPI applies proven architectural patterns to maintain clean separation of concerns, protocol agnostic APIs, and idempotent request handling:

### Anticorruption Layer / Adapter Pattern (Frontend)

**Location:** `frontend/src/api/authorsApi.js`, `booksApi.js`

The frontend API client layer insulates React components from protocol complexity by adapting two completely different transport mechanisms (REST and SOAP) into a single, consistent JSON interface.

- **REST requests** are sent via Axios and return JSON natively
- **SOAP requests** build a 1.1 envelope, parse the XML response, and normalize it back to the same JSON shape
- **Uniform interface:** Every public function (`fetchAuthors()`, `createAuthor()`, etc.) accepts an optional `apiType` parameter (default REST) and returns identical response shapes regardless of transport
- **UI agnostic:** React components never know whether data came from REST or SOAP

**Benefit:** Runtime protocol switching without touching component code; new transports (GraphQL, gRPC) can be added to `apiConfig.js` without changing consumers.

### Repository Pattern (Backend)

**Location:** `backend/src/main/java/com/messalas/omniapi/repository/`

Data access is abstracted behind Spring Data JPA `JpaRepository` interfaces (`AuthorRepository`, `BookRepository`, `UserRepository`, `IdempotencyKeyRepository`). Services depend on repositories, never directly on JDBC or SQL.

**Benefit:** Swappable data stores (PostgreSQL ↔ H2 ↔ SQLite) with zero service-layer changes; testable via mocks.

### Service Layer Pattern (Backend)

**Location:** `backend/src/main/java/com/messalas/omniapi/service/`

Business logic lives exclusively in services (`AuthorService`, `BookService`, `UserService`, `IdempotencyService`, `BorrowService`). Controllers validate and delegate; services handle transactions, exceptions, and state changes.

**Benefit:** Business rules are testable in isolation; controllers remain thin; both REST and SOAP endpoints call the same service method, ensuring consistency.

### Data Transfer Object (DTO) Pattern

**Location:** `backend/src/main/java/com/messalas/omniapi/model/dto/`

API contracts use DTOs (`AuthorDTO`, `BookDTO`, `BookAuthorDTO`, `UserDTO`) rather than exposing JPA entities directly. DTOs define the shape returned to clients; entities never cross service boundaries.

**Benefit:** Decouples API contracts from database schema; entities can evolve without breaking clients; prevents lazy-loading and circular reference issues in JSON serialization.

### Object Mapper Pattern (MapStruct)

**Location:** `backend/src/main/java/com/messalas/omniapi/model/mappers/`

MapStruct `@Mapper` interfaces auto-generate compile-time DTO↔Entity conversions. Field mappings use `@Mapping` annotations for non-trivial cases (e.g., `id` → `authorId`).

**Benefit:** Type-safe, zero-runtime-reflection entity-to-DTO conversion; mapping code is auditable and version-controlled, not buried in utility classes.

### Builder Pattern

**Lombok `@Builder` (preferred):** DTOs use Lombok's `@Builder` annotation, which generates a compile-time nested builder class with a fluent setter for each field and a `build()` method. Construction is explicit, order-independent, and readable.

**Manual Builders (legacy):** `builders/` directory contains hand-written builders for complex multi-step DTO construction (e.g., `BookAuthorDTOBuilder`). New code should use Lombok `@Builder` instead.

**Entities:** JPA entities use Lombok `@Getter` / `@Setter` (not `@Data`) to avoid Hibernate-incompatible `equals()`/`hashCode()` generation. They also declare `@NoArgsConstructor` so JPA can instantiate them, and `@Builder` for test convenience.

### Strategy Pattern (Runtime Protocol Switching)

**Location:** `frontend/src/api/apiConfig.js`, `authorsApi.js`, `booksApi.js`

Each API function branches on `apiType` to select the request strategy (REST via Axios or SOAP via envelope building). The strategy selection is deferred to runtime, not compile time, enabling the AdminPage UI to toggle protocols without redeploying.

**Benefit:** Clients can compare REST vs. SOAP behavior side-by-side; new strategies (WebSockets, GraphQL) integrate by adding a case to the branch and extending `apiConfig`.

### Chain of Responsibility (Servlet Filter Chain)

**Location:** `security/SecurityConfig.java`, `security/RateLimitFilter.java`

The servlet filter chain is ordered explicitly: `RateLimitFilter` (@Order -101) runs first to check rate limits, then three `SecurityFilterChain` beans (@Order 1, 2, 3) handle authorization in sequence (OAuth2 server, JWT resource server, permit-all catch-all). Each filter passes the request to the next via `chain.doFilter()`.

**Benefit:** Cross-cutting concerns (rate limiting, authentication, authorization) are decoupled and testable in isolation; new concerns integrate by adding a new filter with an explicit order.

### Compensating Action (Rollback on Failure)

**Location:** `service/IdempotencyService.java`, `service/BorrowService.java`

When a non-idempotent operation fails, a compensating action rolls back partial state: `IdempotencyService.deleteKey()` removes the idempotency key in a separate `REQUIRES_NEW` transaction so the client can safely retry with the same key. Similarly, `BorrowService` releases the idempotency key on business-logic failures (e.g., book not available) so stock can be replenished and retried.

**Benefit:** Clients can confidently retry after transient failures; failed requests don't leave stale idempotency records.

### Interceptor (Request/Response Interception)

**Location:** `frontend/src/api/client.js`

The Axios client instance configures interceptors: request interceptor injects `Authorization: Bearer <token>` on every outbound request; response interceptor catches `401 Unauthorized`, clears localStorage, and redirects to `/login`.

**Benefit:** Auth concerns (token injection, expiry handling) are centralized; components never handle these details directly.

### Facade (Service Coordination)

**Location:** `service/BorrowService.java`, `api/auth/AuthController.java`

`BorrowService.borrowBook()` coordinates three concerns: idempotency registration, stock availability check, and stock decrement—hiding the complexity behind a single public method. `AuthController` similarly wraps Spring Security's `AuthenticationManager`, accepting a login request and issuing a session.

**Benefit:** Complex multi-step operations are presented as a single, testable unit; callers don't need to orchestrate sub-operations.

### Idempotency Pattern

**Location:** `backend/src/main/java/com/messalas/omniapi/service/IdempotencyService.java`, frontend form logic

Non-idempotent POST operations (`createAuthor`, `addBook`, `addBookAuthor`) require an `Idempotency-Key` header (REST) or `idempotencyKey` XML element (SOAP). The service registers the key in a table with PK constraint; duplicate keys are rejected atomically. On business logic failure, the key is deleted (REQUIRES_NEW transaction) so the client can retry safely.

**Frontend:** `AuthorForm.jsx` and `BookForm.jsx` generate a UUID on mount and reuse it for all retries of that form submission.

**Benefit:** Clients can retry without side effects; request deduplication is atomic and database-agnostic (H2/PostgreSQL/SQLite).

### Optimistic Locking Pattern

**Location:** `backend/src/main/java/com/messalas/omniapi/model/entities/BookEntity.java`, `AuthorEntity.java`

Entities carry a `@Version Long version` column managed by Hibernate. DTOs expose this field so clients always know the current version. Update requests must include the version; Hibernate issues `UPDATE … WHERE id=? AND version=?` using the client's expected version. Concurrent modification raises `ObjectOptimisticLockingFailureException` → **409 Conflict** (REST) / client SOAP fault.

**Benefit:** Prevents lost updates under concurrent writes; no distributed locks or pessimistic read-locks needed; clients learn of conflicts and can retry with a fresh fetch.

---

## Development Process Patterns

OmniAPI enforces several process disciplines to maintain consistency and prevent common team pitfalls, especially around AI-assisted development.

### 1. Agent-Readable Constitution (`CLAUDE.md`)

**Purpose:** Establish invariants and rules that AI agents (and humans) must follow.

**Key rules:**
- Business logic lives **only in `service/`**; controllers validate, delegate, and map errors.
- Every operation exposed on **both REST and SOAP**, calling the same service method.
- **No silent deviations**: if code makes the approved design impossible, stop and propose a spec change.
- Non-idempotent POSTs require an idempotency key (see docs/Architecture.md, "Idempotency Keys").
- **Never commit** `.env`, keystores, or generated source code (`target/`).

**Reasoning:** Constraints act as guardrails for AI code generation. Without explicit invariants, an agent might silently optimize away protocol parity, duplicate business logic, or skip security checks. By writing the rules as executable constraints, the project becomes self-documenting and auditable.

### 2. Requirement-to-Test Traceability

**Pattern:** Each requirement in a spec has an ID (e.g., R1, R2, N1). Every test for that requirement includes the ID in its `@DisplayName`. The `/audit-docs` skill checks that every requirement has at least one test.

**Example:**
```java
@Test
@DisplayName("R5: when SOAP is selected, calls use the SOAP endpoint")
void testSOAPEndpointSelection() { ... }
```

**Benefit:** Traceability is enforced, not aspirational. Missing test coverage is caught immediately. When specs ship, the test suite becomes the living documentation of what was actually built.

### 3. Single-Source-of-Truth with Drift Audits (`/audit-docs`)

**Pattern:** Each architectural fact lives in exactly one doc. Other docs link to it, never duplicate it. The `/audit-docs` skill verifies that documentation matches the current code.

**Example fact ownership:**
- Idempotency keys: `docs/Architecture.md` section "Idempotency Keys" (single source)
- Security filters: `docs/Security.md` section "Active filter chains" (single source)
- Roadmap: `docs/implementation-roadmap.md` (single source; Jira mirrors it, not vice versa)

**Verification discipline:** Before documenting a new feature, the author reads the actual source code (not memory or intuition). This "verify before writing" rule catches design/code mismatches early.

**Benefit:** Doc rot is prevented. When code changes, one edit updates the fact everywhere (via links). Conflicts are visible and trigger spec discussions.

---

## Key Conventions & Patterns

### Entity-DTO Mapping with MapStruct
- Every `*Entity` has a matching `*DTO` with `@Mapper` interface in `mappers/`
- Mappers use `@Mapping` annotations for non-trivial field mappings (e.g., `@Mapping(source="authorEntity.id", target="authorId")`)
- Services call mapper methods: `BookMapper.bookEntityToBookDTO(entity)` returns DTO

**Example**:
```java
@Entity
public class AuthorEntity {
    @Id Long id;
    @Column String name;
    // Lombok auto-generates getters/setters
}

public class AuthorDTO {
    Long authorId;     // != entity's "id"
    String authorName; // != entity's "name"
}

@Mapper(componentModel = "spring")
public interface AuthorMapper {
    @Mapping(source="id", target="authorId")
    @Mapping(source="name", target="authorName")
    AuthorDTO entityToDTO(AuthorEntity entity);
}
```

### SOAP Namespace & Code Generation
- **WSDL Namespace**: All SOAP endpoints bind to `http://spring.io/guides/gs-producing-web-service`
- **XSD Files** in `backend/src/main/resources/xsd/` auto-generate Java classes in `target/generated-sources/xjc/` with package `bookshelf.generated`
- Controllers use `@Endpoint`, `@PayloadRoot(namespace=..., localPart="...")`, `@ResponsePayload` annotations
- SOAP requests must use correct XML namespace in request payloads

### Exception Handling
- Custom exceptions (e.g., `AuthorServiceException`, `BookValidationException`) in `exceptions/`
- Service layer throws `EntityNotFoundException` for missing records (caught by controllers); `UserService.loadUserByUsername` is the one exception, throwing Spring Security's `UsernameNotFoundException` instead — both are mapped to 404 by `RESTExceptionHandler`
- SOAP fault mapping via `@SoapFault(faultCode = FaultCode.SERVER)`
- `OptimisticLockConflictException` — annotated `@SoapFault(faultCode = FaultCode.CLIENT)`; caught by `RESTExceptionHandler` as **409 Conflict** for REST callers

### Transactional Boundaries
- Mark service methods `@Transactional` when modifying data (e.g., delete operations)
- Rollback on `RuntimeException` (not checked exceptions)

### Rate Limiting

**Location:** `security/RateLimitFilter.java`

The application implements per-IP rate limiting on sensitive endpoints:
- `POST /api/auth/login`: 5 attempts/minute (brute-force protection)
- Write methods on `/api/rest/**`: 20 requests/minute
- `POST /api/ws` (SOAP): 100 requests/minute

**IP Resolution:** The filter uses `X-Forwarded-For` header to identify the client IP. Specifically, it takes the first (leftmost) IP from the comma-separated list: `X-Forwarded-For: client, proxy1, proxy2 → extract "client"`.

⚠️ **Assumption — Trusted Proxy Required:** This implementation **assumes the application is deployed behind a trusted reverse proxy** (e.g., nginx, AWS ALB, Cloudflare) that sets `X-Forwarded-For` based on the real client IP. If the application is exposed directly to the internet without such a proxy, clients can spoof the `X-Forwarded-For` header to bypass per-IP limits. **Mitigation:** Restrict `X-Forwarded-For` trust to known proxy IPs only (requires custom filter enhancement), or deploy behind a trusted proxy that overwrites the header.

### Idempotency Keys

`POST /api/rest/createAuthor`, `POST /api/rest/addBook`, `POST /api/rest/addBookAuthor`, and `POST /api/rest` (create user) require an `Idempotency-Key: <UUID>` request header.

**Contract:**
- Missing or blank key → **400 Bad Request**.
- New key → key is stored atomically in `idempotency_keys` (PK constraint), then business logic runs.
- Duplicate key → **409 Conflict** (`DuplicateRequestException`).
- Business logic failure → key is deleted in a separate `REQUIRES_NEW` transaction so the client can safely retry with the same key.
- Concurrent duplicate keys are handled by the PostgreSQL/H2 primary-key constraint; no `existsById + save` race.

**Frontend:** `AuthorForm.jsx` and `BookForm.jsx` generate a UUID via `crypto.randomUUID()` in `useState` initializer (once per form open). The same key is reused for any retry of that submit. A new form open means a new key — a new logical operation.

**SOAP equivalent:** `idempotencyKey` is an optional `xs:string` element added to `CreateAuthorRequest`, `CreateBookRequest`, `CreateBookAuthorRequest`, and `CreateUserRequest` in the XSD. The SOAP controllers validate its presence (missing → `AuthorValidationException`/`BookValidationException`/`UserValidationException` → `FaultCode.CLIENT` SOAP fault), call `IdempotencyService.registerKey()`, and on duplicate `DuplicateRequestException` is annotated `@SoapFault(faultCode = FaultCode.CLIENT)` so Spring WS maps it to a client SOAP fault automatically.

**Key files:**
- `model/entities/IdempotencyKeyEntity.java` — JPA entity mapping to `idempotency_keys` table
- `repository/IdempotencyKeyRepository.java` — `JpaRepository<IdempotencyKeyEntity, String>` + `deleteByCreatedAtBefore(Instant)`
- `exceptions/DuplicateRequestException.java` — maps to 409 via `RESTExceptionHandler`
- `service/IdempotencyService.java` — `registerKey()`, `deleteKey()` (both `REQUIRES_NEW`), `cleanupStaleKeys()` (scheduled)
- `security/SchedulingConfig.java` — `@EnableScheduling` + virtual-thread `ThreadPoolTaskScheduler` bean
- `api/rest/AuthorRESTController.java`, `BooksRESTController.java`, `UserRESTController.java` — enforce header, wrap service calls
- `api/soap/AuthorSOAPController.java`, `BookSOAPController.java`, `UserSOAPController.java` — read `request.getIdempotencyKey()`, same guard + rollback pattern
- `backend/src/main/resources/xsd/author.xsd`, `book.xsd`, `bookshelf.xsd`, `user.xsd` — `idempotencyKey` element on create requests
- `src/api/authorsApi.js`, `booksApi.js` — pass `idempotencyKey` as second argument
- `components/authors/AuthorForm.jsx`, `components/books/BookForm.jsx` — generate key on mount

#### TTL Cleanup & Limitation

Stale idempotency keys (older than 24 hours) are removed by a scheduled background job so the `idempotency_keys` table does not grow unboundedly.

**Schedule:** `initialDelay = 60 s`, `fixedDelay = 1 h` (delay measured from completion, not start — prevents overlap).

**Virtual threads:** `SchedulingConfig` configures a `ThreadPoolTaskScheduler` with a `Thread.ofVirtual()` factory (Java 23, Spring Boot 3.2+ compatible). The scheduler pool size is 2, capping concurrent scheduled tasks while keeping thread overhead negligible.

**Cleanup method** (`IdempotencyService.cleanupStaleKeys()`):
1. Computes `cutoff = Instant.now().minus(Duration.ofDays(1))`.
2. Calls `repository.deleteByCreatedAtBefore(cutoff)` — a single bulk `DELETE` JPQL query with `@Modifying(clearAutomatically = true) @Transactional`.
3. Logs `"Starting idempotency key cleanup"` at INFO, then `"Deleted N stale keys in Xms"` on success, or `"Idempotency key cleanup failed"` at ERROR on exception. Exceptions are never rethrown.

**Cross-database:** The JPQL `DELETE FROM IdempotencyKeyEntity WHERE createdAt < :cutoff` is dialect-neutral and runs on H2, PostgreSQL, and SQLite without modification.

**⚠️ Limitation — 24-hour key expiry:** After a key is older than 24 hours and deleted by the cleanup job, a retry with the same key will **re-execute the operation**, not return the original result. This is a tradeoff: without TTL, the table grows unboundedly; with TTL, very long-lived retry windows (> 24h) lose idempotency guarantees. In practice, clients should retry within seconds or minutes, not hours or days. If your use case requires longer idempotency windows, increase the TTL in `IdempotencyService.cleanupStaleKeys()` and adjust the cleanup schedule accordingly.

**Tests:**
- Unit: `IdempotencyServiceTest` — mocks repository, verifies cutoff ≈ 1 day ago via `ArgumentCaptor`, asserts INFO/ERROR log messages via Logback `ListAppender`.
- Integration: `IdempotencyCleanupIT` — inserts 3 stale + 2 fresh rows, calls `cleanupStaleKeys()`, asserts exactly 3 rows deleted. Run against other profiles: `./mvnw verify -Dspring.profiles.active=postgres` or `sqlite`.

### Optimistic Locking

`BookEntity` and `AuthorEntity` carry a `@Version Long version` column managed by Hibernate. Every `BookDTO`/`AuthorDTO` exposes this field so the client always knows the current version after a GET or successful PUT.

**Update contract:**
- Client must include `version` in every PUT/SOAP-update body; omitting it returns **400 Bad Request**.
- Service sets `entity.version = dto.version` before `saveAndFlush()`, so Hibernate issues `UPDATE … WHERE id=? AND version=?` using the client's expected version.
- Concurrent modification → `ObjectOptimisticLockingFailureException` → `OptimisticLockConflictException` → **409 Conflict** (REST) / `FaultCode.CLIENT` SOAP fault.
- Successful update returns the saved DTO (with the new incremented version) so the client can continue without a re-fetch.

**Key files:**
- `model/entities/BookEntity.java`, `AuthorEntity.java` — `@Version Long version`
- `model/dto/BookDTO.java`, `AuthorDTO.java` — `Long version` field
- `model/mappers/BookMapper.java`, `AuthorMapper.java` — `version` mapped in both directions
- `exceptions/OptimisticLockConflictException.java` — `@SoapFault(faultCode = FaultCode.CLIENT)`
- `exceptions/RESTExceptionHandler.java` — maps `OptimisticLockConflictException` → 409
- `api/soap/BookSOAPController.java`, `AuthorSOAPController.java` — `UpdateBookRequest`/`UpdateAuthorRequest` operations with version propagation
- `backend/src/main/resources/xsd/book.xsd`, `author.xsd` — `<version>` element added to `Book`/`Author` complex types

### Book Borrowing (Idempotent)

`BookEntity`/`BookDTO` carry a `remainingBooks` (`Integer`) field tracking the number of copies available to borrow. It is set on create (`saveBook`/`saveBookAuthor`) and update (`updateBook`), and returned on every GET so the client can display current availability (see `BookList.jsx`'s "Available" column).

`BorrowService.borrowBook(UserDetails user, BookDTO book, String idempotencyKey)` decrements `remainingBooks` by one:
- `remainingBooks == null || <= 0` → `BookNotAvailableException` (no copies left).
- Book not found by id → `EntityNotFoundException`.
- Otherwise decrements and saves via `BookRepository`; `BookEntity`'s existing `@Version` column protects against lost updates under concurrent borrows.

**Idempotency:** reuses the same `IdempotencyService.registerKey()`/`deleteKey()` pattern as the create endpoints, but the guard lives in the service itself (not the controller), since both REST and SOAP call the same `BorrowService` method. A retry with the same key short-circuits with `DuplicateRequestException` before the book is ever touched — the stock is never double-decremented. On any other failure (not found, not available), the key is released so the client can retry with the same key once the underlying issue is fixed (e.g. stock replenished).

**Contract:**
- REST: `POST /api/rest/books/{id}/borrow`, `Idempotency-Key: <UUID>` header, user identity read from `@AuthenticationPrincipal Jwt`. Missing key → 400; no stock → 409 (`BookNotAvailableException` mapped by `RESTExceptionHandler`); duplicate key → 409; book not found → 404.
- SOAP: `BorrowBookRequest { idempotencyKey?, bookId }` / `BorrowBookResponse { success, message? }` in `book.xsd`, same namespace as other Book operations. User identity is read from `SecurityContextHolder`'s `Jwt` principal (not from the request body) — SOAP calls without a valid Bearer JWT get a `BookValidationException` client fault.

**Key files:**
- `service/BorrowService.java` — core idempotent borrow logic
- `exceptions/BookNotAvailableException.java` — `@SoapFault(faultCode = FaultCode.CLIENT)`; mapped to 409 by `RESTExceptionHandler`
- `api/rest/BorrowRESTController.java` — `POST /api/rest/books/{id}/borrow`
- `api/soap/BorrowSOAPController.java` — `BorrowBookRequest`/`BorrowBookResponse` `@Endpoint`
- `backend/src/main/resources/xsd/book.xsd` — `BorrowBookRequest`/`BorrowBookResponse` elements
- `components/books/BookForm.jsx`, `BookList.jsx` — `remainingBooks` input field and "Available" column
- Tests: `unit/BorrowServiceTest.java` (mocked repository/IdempotencyService), `integration/BorrowRestIT.java`, `integration/BorrowSOAPIT.java`

**Note on SOAP auth:** making the SOAP identity check work required two fixes to `SecurityConfig`'s resource-server chain — see the Security & Authorization section below.

---

## Testing Patterns

### Unit Tests (`backend/src/test/java/**/*Test.java`)
- Use `@ExtendWith(MockitoExtension.class)` for mocking
- REST controller tests: `@WebMvcTest(controllers={...})` with `@MockBean` for services
- Service tests: `@InjectMocks` service + `@Mock` repositories
- Setup mock data in `@BeforeEach`, reset with `reset(mockObj)` if needed
- Assert via `assertEquals()`, `assertNotNull()`, verify calls with `verify(service).method()`

**Pattern**:
```java
@ExtendWith(MockitoExtension.class)
public class AuthorServiceTest {
    @InjectMocks private AuthorService authorService;
    @Mock private AuthorRepository authorRepository;
    
    @Test
    public void testGetAuthorById() {
        AuthorEntity entity = AuthorEntity.builder().id(1L).name("Test").build();
        when(authorRepository.findById(1L)).thenReturn(Optional.of(entity));
        AuthorDTO result = authorService.getAuthorById(1L);
        assertEquals("Test", result.getAuthorName());
    }
}
```

### Integration Tests (`backend/src/test/java/**/*IT.java`)
- Use `@SpringBootTest(webEnvironment = RANDOM_PORT)` with `@ActiveProfiles("h2")`
- SOAP tests: Setup `Jaxb2Marshaller` in `@BeforeEach` with context path `"bookshelf.generated"`
- Create `WebServiceTemplate` and set marshaller/unmarshaller + URI `"http://localhost:" + port + "/api/ws"`
- Call endpoints that return XSD-generated objects

### Test Coverage Requirements
- **JaCoCo minimum**: 80% code coverage (includes line coverage checks)
- **Exclusions** (pre-configured in pom.xml): Generated SOAP classes, DTOs, Entities, `*Application` class, `HelloWorldController`

### Database Tests Setup
- Use `DatabaseConnectionTest.java` to validate connectivity with current profile
- Connection details pulled from active `application-*.properties`

---

## Frontend

A React 18 single-page application lives in `frontend/` at the project root.

### Stack
- **Framework**: React 18 + React Router 6
- **Build tool**: Vite 5
- **Styling**: Tailwind CSS 3
- **HTTP client**: Axios 1.x
- **Dev port**: `http://localhost:5173` (proxies `/api` → `http://localhost:9090`)

### Running the Frontend
```bash
cd frontend
npm install       # first time only
npm run dev       # starts Vite dev server at http://localhost:5173
npm run build     # production build to frontend/dist/
```

### Directory Structure
```
frontend/
├── package.json
├── vite.config.js          # /api proxy → localhost:9090
├── index.html
├── tailwind.config.js
├── postcss.config.js
└── src/
    ├── index.css           # Tailwind directives
    ├── main.jsx            # React root, wraps <AuthProvider>
    ├── App.jsx             # Router: /login → LoginPage, /oauth/callback → OAuthCallbackPage, /admin → AdminPage (protected)
    ├── auth/
    │   └── pkce.js         # Hand-rolled PKCE helper (code_verifier/code_challenge/state via Web Crypto)
    ├── context/
    │   └── AuthContext.jsx # Stores JWT access token in localStorage (key: omniapi_access_token)
    ├── api/
    │   ├── client.js       # Axios instance, injects Authorization: Bearer header on every request
    │   ├── apiConfig.js    # ApiType enum + runtime REST/SOAP protocol-switching config (see below) — SOAP envelope build/parse, per-type endpoints/headers
    │   ├── authorsApi.js   # getAuthors, getAuthor, createAuthor, updateAuthor, deleteAuthor — each takes an optional apiType
    │   └── booksApi.js     # getBooks, addBook, addBookAuthor, updateBook, deleteBook — each takes an optional apiType
    ├── pages/
    │   ├── LoginPage.jsx        # Redirects to the backend's /oauth2/authorize with PKCE params
    │   ├── OAuthCallbackPage.jsx # Exchanges the authorization code for a JWT at /oauth2/token
    │   └── AdminPage.jsx        # API-type selector, Authors | Books tabs, Sign Out
    └── components/
        ├── authors/
        │   ├── AuthorList.jsx  # Table with inline Edit/Delete; opens AuthorForm panel
        │   └── AuthorForm.jsx  # Shared create/update form (fields: authorName, dateOfBirth, countryOfOrigin)
        └── books/
            ├── BookList.jsx    # Table with inline Edit/Delete; opens BookForm panel
            └── BookForm.jsx    # Shared create/update form; author selected from dropdown
```

### Runtime API Protocol Switching (`api/apiConfig.js`)

`authorsApi.js` and `booksApi.js` are built around a shared `apiType` parameter (default `'rest-default'`) rather than being pure REST wrappers. `apiConfig.js` exports a frozen `ApiType` enum (`{ value, label, implemented }`) — the only list of API types: `REST` (`rest-default`), `SOAP` (`soap`), and `WEBSOCKETS`, `GRAPHQL`, `GRPC`, which are `implemented: false` placeholders (roadmap Tier 0c–0e). Only REST and SOAP have endpoint configs; any other value resolves to REST. `apiConfig.js` is the single source of truth mapping each type to concrete endpoints/headers. SOAP builds a SOAP 1.1 envelope, POSTs it to `/api/ws`, and parses the XML response back into the same JSON shape the REST endpoints return (including SOAP fault extraction), so calling code is transport-agnostic.

**API-type selector (`AdminPage.jsx`):** a button per `ApiType` value sits above the Authors/Books tabs. The selected type (default REST) is passed as an `apiType` prop to `AuthorList`/`BookList`, which forward it to their forms and to every list/create/update/delete call, and reload their data when it changes. Clicking WebSockets, GraphQL or gRPC does nothing (TODO handlers). REST/SOAP choices are stored in `localStorage` (`omniapi.apiType`) and restored on load; a missing, unknown or unimplemented stored value falls back to REST. There is no frontend test runner; this behaviour is verified by `npm run build` and manual checks (see [spec 0002](specs/0002-admin-api-type-selector.md)).

### Authentication Flow
1. `LoginPage.jsx` renders a username/password form inside the React/Tailwind SPA.
2. On submit, it POSTs `{username, password}` JSON to `POST http://localhost:9090/api/auth/login` (`AuthController.java`) with `credentials: 'include'`. The backend validates against the `app_user` table via `OmniApiUserDetailsService`, establishes a Spring Security session (sets `JSESSIONID` cookie), and returns `200` or `401 {"error":"Invalid credentials"}`. Invalid credentials show an inline error in the React form — the user never leaves the SPA.
3. On `200`, `LoginPage.jsx` generates PKCE params (`src/auth/pkce.js`), stores `code_verifier`/`state` in `sessionStorage`, and does `window.location.assign(http://localhost:9090/oauth2/authorize?...)`. Because the `JSESSIONID` cookie is sent with this navigation, Spring sees the already-authenticated session and issues an authorization code immediately — **Spring's `/login` page is never shown**.
4. The browser is redirected to `http://localhost:5173/oauth/callback?code=...&state=...`.
5. `OAuthCallbackPage.jsx` validates `state`, exchanges the code at `POST http://localhost:9090/oauth2/token` (grant_type=authorization_code + code_verifier), and stores the JWT via `AuthContext.setTokens(...)`, navigating to `/admin`.
6. `client.js` reads `omniapi_access_token` from localStorage and injects `Authorization: Bearer <token>` on every `/api/rest/**` request; a `401` response clears storage and redirects to `/login`.
7. Logout clears localStorage and redirects to `/login`. Re-authentication after token expiry (15 min) is always a fresh round trip — no silent refresh (no refresh tokens are issued for public PKCE clients by Spring Authorization Server).
- **Credentials**: loaded from the `app_user` table. H2/SQLite profiles seed `admin`/`admin` via `UserDataLoader` on first startup. Postgres uses `OMNIAPI_ADMIN_USERNAME`/`OMNIAPI_ADMIN_PASSWORD` from `.env` (defaults to `admin`/`admin` if unset).

### Adding a New Frontend Feature
1. Add the API function in `src/api/authorsApi.js` or `booksApi.js` (mirrors a backend endpoint).
2. Create or update the component in `src/components/`.
3. Import and render it in the relevant page (`AdminPage.jsx` or a new page).
4. Add a `<Route>` in `App.jsx` if it's a new page.

## Build & Development Workflow

### Maven Commands
All Maven commands run from the `backend/` subdirectory (where `mvnw` and `pom.xml` are located).
```bash
cd backend

# Full build with tests
./mvnw clean package

# Build without tests
./mvnw clean package -DskipTests

# Run specific profile
./mvnw clean package -Ph2  # Sets spring.profiles.active=h2

# Run unit tests only (Surefire)
./mvnw test

# unit + integration tests + JaCoCo check
./mvnw verify

# Check test coverage report
./mvnw verify  # Generates to target/site/jacoco/index.html
```

**Note:** CLAUDE.md and README.md also document these same commands; all assume `cd backend` first or run from that directory.

### IDE Run Configurations
**IntelliJ IDEA** includes pre-configured "OmniAPI (H2)", "OmniAPI (PostgreSQL)", "OmniAPI (SQLite)" run configs—select from dropdown and Run.

### Docker for PostgreSQL
```bash
docker-compose up -d      # Starts PostgreSQL on port 5432
docker-compose down       # Stops container
# Credentials: read from .env (gitignored, not documented here)
```

---

## Security & Authorization

Full filter-chain contract (chain orders, matchers, CSRF, test profile) and the HTTPS/TLS opt-in contract (enable flags, keystore, HSTS) are owned by [`docs/Security.md`](Security.md#1a-application-security) — see "Active filter chains" and the "HTTPS / TLS (opt-in)" bullet there. In short: three `SecurityFilterChain` beans outside the test profile (`AuthorizationServerConfig` @Order(1) for `/oauth2/*`, `SecurityConfig`'s `resourceServerFilterChain` @Order(2) for `/api/rest/**` + `/api/ws`/`/api/ws/**` as a stateless JWT resource server, and `defaultFilterChain` @Order(3) as the permit-all catch-all serving `/login`), plus `OmniApiUserDetailsService` (DB-backed `UserDetailsService`) and `AuthController` (`POST /api/auth/login`, session-based, not under `/api/rest/**`).

---

## Common Tasks

### Add a New REST Endpoint
1. Create method in service (e.g., `AuthorService.searchByName(String)`)
2. Add `@GetMapping` or `@PostMapping` in controller (e.g., `AuthorRESTController`)
3. Map entities to DTOs in the service layer (MapStruct), not the controller
4. Write unit test for controller + service layer
5. Ensure 80% coverage; run `./mvnw verify`

### Add a New SOAP Operation
1. Define XSD element/complexType in `backend/src/main/resources/xsd/` (e.g., add to `bookshelf.xsd`)
2. Run `./mvnw clean compile` to auto-generate Java classes in `target/generated-sources/xjc/bookshelf/generated/`
3. Create `@PayloadRoot(@RequestPayload)` + `@ResponsePayload` method in SOAP controller
4. Use correct namespace: `http://spring.io/guides/gs-producing-web-service`
5. Write integration test in `*IT.java` with `Jaxb2Marshaller`

### Switch Databases for Testing
- Edit IDE run config to use different `-Dspring-boot.run.arguments="--spring.profiles.active=postgres"`
- Or set Maven profile: `./mvnw test -Ppostgres`
- PostgreSQL requires `docker-compose up -d` first

### Fix Test Coverage Issues
1. Run `./mvnw verify` to generate JaCoCo report
2. Open `target/site/jacoco/index.html` in browser
3. Focus on untested lines in service/controller classes (DTOs/Entities excluded)
4. Add test cases in `*Test.java` (unit) or `*IT.java` (integration)

---

## File Organization Summary

```
frontend/                                   # React SPA (Vite + Tailwind)
├── src/
│   ├── context/AuthContext.jsx             # Auth state + localStorage
│   ├── api/                                # Axios wrappers for REST endpoints
│   ├── pages/LoginPage.jsx                 # Login form
│   ├── pages/AdminPage.jsx                 # Authors | Books admin tabs
│   └── components/authors/ books/         # List + Form components per entity

backend/src/main/java/com/messalas/omniapi/
├── SpringBootDemoAApplication.java         # Entry point
├── api/
│   ├── auth/                               # Auth endpoints (login, not under /api/rest/**)
│   │   ├── AuthController.java             # POST /api/auth/login → 200/401 JSON
│   │   └── LoginRequest.java               # Record {username, password}
│   ├── rest/                               # REST endpoints (@RestController)
│   │   └── UserRESTController.java         # User CRUD; REST-only today (no SOAP — see implementation-roadmap.md)
│   └── soap/                               # SOAP endpoints (@Endpoint)
├── service/                                # Business logic (@Service)
│   ├── UserService.java                    # User CRUD + loadUserByUsername() (Spring Security UserDetailsService)
│   ├── IdempotencyService.java             # registerKey() / deleteKey() (REQUIRES_NEW) + cleanupStaleKeys() (@Scheduled)
│   └── BorrowService.java                  # Idempotent borrowBook(): decrements BookEntity.remainingBooks
├── repository/                             # Data access (JpaRepository)
│   └── IdempotencyKeyRepository.java       # JpaRepository<IdempotencyKeyEntity, String> + deleteByCreatedAtBefore()
├── model/
│   ├── entities/                           # JPA @Entity classes
│   │   └── IdempotencyKeyEntity.java       # Maps to idempotency_keys table (PK = key string)
│   ├── dto/                                # DTOs for API contracts
│   ├── mappers/                            # MapStruct @Mapper interfaces
│   └── builders/                           # Manual builders
├── security/                               # Spring Security + scheduling config
│   ├── SchedulingConfig.java               # @EnableScheduling + virtual-thread ThreadPoolTaskScheduler
│   ├── OmniApiUserDetailsService.java      # Implements UserDetailsService → queries app_user table
│   └── oauth/AuthorizationServerConfig.java # Self-hosted OAuth2 Authorization Server
├── exceptions/                             # Custom exceptions + SOAP faults
│   ├── DuplicateRequestException.java      # @SoapFault(CLIENT); REST → 409 via RESTExceptionHandler
│   └── BookNotAvailableException.java      # @SoapFault(CLIENT); REST → 409 via RESTExceptionHandler
└── db/                                     # Database loaders (CommandLineRunner)
    └── UserDataLoader.java                 # Seeds default admin user if app_user is empty (all profiles)

backend/src/main/resources/
├── application*.properties                 # Profile-specific config
├── db_scripts/                             # SQL initialization (h2data.sql, sqlitedata.sql)
└── xsd/                                    # SOAP schema files (auto-gen Java code)

backend/src/test/java/com/messalas/omniapi/
├── DatabaseConnectionTest.java             # Profile connectivity checks
├── unit/                                   # Unit tests (*Test.java, @WebMvcTest/@MockBean)
│   ├── IdempotencyServiceTest.java         # Unit tests for IdempotencyService
│   ├── BorrowServiceTest.java              # Unit tests for BorrowService (mocked BookRepository/IdempotencyService)
│   └── mappers/                            # MapStruct mapper unit tests
└── integration/                            # Integration tests (*IT.java, @SpringBootTest, real DB)
    ├── IdempotencyRestIT.java              # Idempotency behavior over REST (missing key, duplicate, retry)
    ├── IdempotencySOAPIT.java              # Idempotency behavior over SOAP
    ├── IdempotencyCleanupIT.java           # TTL cleanup: inserts stale+fresh rows, asserts only stale deleted
    ├── BorrowRestIT.java                   # Borrow flow over REST: success, duplicate key, no stock, retry-after-release
    └── BorrowSOAPIT.java                   # Borrow flow over SOAP (real JWT via OAuth2TestSupport, not MockMvc)
```

---

## Debugging Tips

1. **Enable SQL logging**: Set `spring.jpa.show-sql=true` in profile properties (already enabled for debugging profiles)
2. **Check active profile**: Most issues stem from wrong profile—use `./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.profiles.active=h2"` explicitly
3. **SOAP namespace mismatch**: Verify XSD file namespace URL matches `@PayloadRoot(namespace=...)` in controller
4. **MapStruct code not generated**: Run `./mvnw clean compile` to trigger annotation processing; check `target/generated-sources/annotations/` (MapStruct/Lombok output — JAXB/XJC SOAP classes go to `target/generated-sources/xjc/` instead)
5. **H2 console**: When using h2 profile, browse to `http://localhost:9090/h2-console` (credentials: user=sa, password=password)
6. **Build failures**: Always run `./mvnw clean` before `package` if stale generated classes cause issues

---

## Database Troubleshooting & Development

### Access PostgreSQL Container CLI

To troubleshoot or run SQL commands directly against the running Postgres container:

```bash
# Connect to psql inside the running container (reads POSTGRES_USER/POSTGRES_DB from .env)
docker exec -it omniapi-postgres psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"

# Run a query directly
docker container exec -it omniapi-postgres psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c  "SELECT * FROM app_user";
```

Once connected, you can run SQL queries:
```sql
-- Check authors table
SELECT * FROM author;

-- Check books table
SELECT * FROM book;

-- Count rows
SELECT COUNT(*) FROM author;
SELECT COUNT(*) FROM book;

-- List all tables
\dt

-- Exit psql
\q
```

### Quick Commands (One-Liners)

```bash
# Query without entering psql shell
docker exec omniapi-postgres psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT COUNT(*) FROM author;"

# Dump database schema
docker exec omniapi-postgres pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" --schema-only

# Check if Postgres is ready
docker exec omniapi-postgres pg_isready -U "$POSTGRES_USER" -d "$POSTGRES_DB"
```

### Environment Variables
Defined in `.env` (gitignored — actual values are never committed; read them locally if needed):
- **POSTGRES_USER**
- **POSTGRES_DB**
- **POSTGRES_PASSWORD**
- **Host**: `localhost` (from host machine), `test-postgres` (from Docker network in CI)
- **Port**: `5432`

---

## Key Dependencies & Versions
- Spring Boot: **3.5.8**
- Java: **23** (target/source in pom.xml)
- PostgreSQL JDBC: **42.7.4**
- SQLite JDBC: **3.46.0.0**
- MapStruct: **1.6.3**
- Lombok: **1.18.34**
- JaCoCo: **0.8.14** (80% coverage minimum)
- Spring WS: **4.0.11** (SOAP framework)

---

## External Resources
- **Security Deep Dive**: `docs/Security.md` (OWASP Top 10 mapping & filter chain)
- **Getting Started**: `README.md` (quick start commands for each database profile)
- **Docker Setup**: `docker-compose.yml` (PostgreSQL only—H2/SQLite don't require containers)

