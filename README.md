# OmniAPI

**A full-stack webapp: one service layer exposed through multiple API paradigms.**

OmniAPI is a **monorepo** (Spring Boot 3 backend + React 18 SPA) designed to demonstrate how to build correctly. The backend serves the same business logic through every major API paradigm. Today: **REST** and **SOAP**. Planned: **GraphQL**, **gRPC**, **WebSockets**—each reusing the existing service layer with zero duplicated logic. The React frontend showcases protocol-agnostic UI code that can consume any of these APIs.

The Books/Authors domain is intentionally simple. The value is in the architecture decisions: protocol-agnostic services, idempotent request handling, optimistic locking, session isolation, rate limiting, contract-first SOAP design, and a testing strategy that proves correctness across multiple database targets.

---

# Why OmniAPI?

Most projects demonstrate CRUD. OmniAPI demonstrates **how to build correctly**.

This project showcases production-oriented engineering practices. Specifically:

* **Protocol symmetry** — REST and SOAP call the same service methods; zero duplicated business logic
* **Idempotency** — Non-idempotent POSTs protected via `Idempotency-Key` header and PK-based deduplication; compensating actions roll back on failure
* **Optimistic locking** — Concurrent updates detected and rejected with 409 Conflict; no pessimistic locks
* **Session isolation** — OAuth2 login (stateful session) separated from JWT Resource Server (stateless); bearer token only on API calls; prevents CSRF + session-bypass attacks
* **Rate limiting** — Per-IP token-bucket throttling before Spring Security; write ops: 20 req/min, SOAP: 100 req/min
* **Contract-first design** — SOAP operations defined in XSD, code generated via JAXB2; REST mirrors the same contracts
* **Multi-database transparency** — H2 (unit tests), PostgreSQL (CI), SQLite (fallback) are interchangeable; enforces database-agnostic service layer
* **Type-safe mapping** — MapStruct generates entity↔DTO conversions at compile time; zero reflection overhead
* **Testing discipline** — 80% JaCoCo coverage minimum enforced in CI; Surefire (unit) → Failsafe (integration) pipeline
* **Exception handling** — Stack traces never leak to clients; specific HTTP semantics (409 for conflict, 404 for not-found, 429 for rate-limit)
* **DevSecOps** — Trivy CVE scanning, gitleaks secret scanning, CI-only artifact builds, HTTPS + HSTS support

---

# Architecture

```
                    React SPA
                       │
                 OAuth2 + PKCE
                       │
                Spring Security
                       │
        ┌──────────────┴──────────────┐
        │                             │
      REST                         SOAP
        │                             │
        └──────────────┬──────────────┘
                       │
                 Service Layer
                       │
                 MapStruct DTOs
                       │
                Spring Data JPA
                       │
      H2 • PostgreSQL • SQLite
```

The application follows a layered architecture:

```
API
    ↓
Service
    ↓
Repository
    ↓
Database
```

Business logic exists only in the service layer. Every API protocol communicates with the same services, avoiding duplicated implementation.

For a detailed explanation of the architecture, project layout, conventions, and extension points, see **docs/Architecture.md**.

---

# Key Design Patterns Demonstrated

| Pattern | Location | Signal |
|---------|----------|--------|
| **Anticorruption Layer** | `frontend/src/api/` | Isolates React components from protocol differences; runtime protocol switching (REST ↔ SOAP) without touching components |
| **Repository Pattern** | `backend/src/main/java/.../repository/` | Data access abstraction; swappable stores (PostgreSQL ↔ H2 ↔ SQLite) with zero service changes |
| **Service Layer** | `backend/src/main/java/.../service/` | Business logic boundary; controllers validate+delegate, services handle transactions; testable in isolation |
| **DTO Pattern** | `backend/src/main/java/.../model/dto/` | API contracts decoupled from database schema; entities never cross service boundaries |
| **Object Mapper (MapStruct)** | `backend/src/main/java/.../model/mappers/` | Compile-time DTO↔Entity conversion; type-safe, zero reflection overhead, auditable mapping code |
| **Builder Pattern** | DTOs use Lombok `@Builder`; entities use manual builders | Fluent, order-independent construction; readable test setup |
| **Strategy Pattern** | `frontend/src/api/apiConfig.js` | Runtime protocol selection; clients can compare REST vs. SOAP side-by-side |
| **Chain of Responsibility** | `backend/.../security/SecurityConfig.java` | Explicit servlet filter ordering (rate limit → auth → authz); each filter passes to next via `chain.doFilter()` |
| **Compensating Action** | `backend/.../service/IdempotencyService.java` | Rollback on failure; deletes idempotency key in separate transaction so retry is safe |

---

# Features

## Backend — Architecture & Patterns

* **Protocol-agnostic services** — REST and SOAP controllers call the same service methods; prevents duplicated business logic
* **Idempotent request handling** — Non-idempotent POSTs (`POST /api/rest/authors/books`, `POST /api/rest/books/author-link`) require `Idempotency-Key` header; PK-based deduplication in PostgreSQL ensures safety on retry; compensating actions roll back on failure
* **Optimistic locking** — `@Version` on entities; concurrent updates rejected with 409 Conflict; prevents lost updates without pessimistic locks
* **Session isolation** — OAuth2 login flow (stateful sessions) isolated from JWT Resource Server (stateless, bearer-token-only); prevents CSRF + session-bypass attacks into the API
* **Rate limiting** — Bucket4j token-bucket per IP; executes before Spring Security (servlet filter order -101); write ops 20 req/min, SOAP 100 req/min
* **Contract-first SOAP** — XSD schemas define request/response contracts; JAXB2 auto-generates Java classes at compile time; ensures protocol-level type safety
* **Type-safe DTOs** — MapStruct generates entity↔DTO conversions at compile time; entities never cross service boundaries
* **Global exception handling** — `RESTExceptionHandler` catches all exceptions, suppresses stack traces (prevents information disclosure), returns specific error codes (409 Conflict, 404 Not Found, 429 Too Many Requests)
* **Multi-database support** — H2 (in-memory, unit tests), PostgreSQL (production-fidelity, CI), SQLite (file-based fallback); zero service-layer changes on swap
* **80% JaCoCo coverage minimum** — enforced in CI; Surefire (unit) → Failsafe (integration) pipeline

## Backend — Infrastructure

* Spring Boot 3.5.8 with Spring Security
* OAuth2 Authorization Server + JWT Resource Server
* Spring Data JPA with optimistic locking
* Spring Web Services (SOAP)
* Bean Validation
* Docker & Docker Compose
* Multi-profile configuration (H2, PostgreSQL, SQLite)

## Frontend

* React 18
* React Router
* Tailwind CSS
* Axios
* OAuth2 Authorization Code + PKCE
* Protected Admin UI

## Infrastructure

* Docker
* Docker Compose
* GitHub Actions
* GHCR image publishing
* Trivy vulnerability scanning
* Gitleaks secret scanning
* JaCoCo coverage
* PostgreSQL integration testing

---

# Quick Start

## Prerequisites

| Tool    | Version                         |
| ------- | ------------------------------- |
| Java    | 23+                             |
| Maven   | 3.x                             |
| Node.js | 18+                             |
| Docker  | Required for PostgreSQL profile |

---

## Backend

### H2

```bash
./mvnw spring-boot:run \
-Dspring-boot.run.arguments="--spring.profiles.active=h2"
```

### PostgreSQL

```bash
cp .env.example .env

docker-compose up -d

./mvnw spring-boot:run \
-Dspring-boot.run.arguments="--spring.profiles.active=postgres"
```

### SQLite

```bash
./mvnw spring-boot:run \
-Dspring-boot.run.arguments="--spring.profiles.active=sqlite"
```

---

## Frontend

```bash
cd frontend

npm install

npm run dev
```

The frontend runs on:

```
http://localhost:5173
```

The backend runs on:

```
http://localhost:9090
```

(Optional HTTPS is available. See **docs/Security.md**.)

---

# Default Credentials

| Profile    | Username              | Password |
| ---------- | --------------------- | -------- |
| H2         | admin                 | admin    |
| SQLite     | admin                 | admin    |
| PostgreSQL | Configured via `.env` |          |

---

# Project Structure

```
frontend/
docs/
src/
docker-compose.yml
pom.xml
```

Important directories:

```
src/main/java/
    api/
    service/
    repository/
    model/
    security/

frontend/src/
    api/
    components/
    context/
    pages/
```

A complete architectural breakdown is available in **docs/Architecture.md**.

---

# Technology Stack

## Backend

* Spring Boot
* Spring Security
* Spring Authorization Server
* Spring Data JPA
* Spring Web Services
* MapStruct
* Lombok
* H2
* PostgreSQL
* SQLite
* JUnit 5
* Mockito
* JaCoCo

## Frontend

* React
* React Router
* Tailwind CSS
* Axios
* Vite

---

# Documentation

| Document                        | Purpose                                                                                       |
| -------------------------------- | ---------------------------------------------------------------------------------------------- |
| `docs/Architecture.md`           | Project architecture, code organization, development conventions, testing, and extension points, including REST/SOAP contracts |
| `docs/Security.md`               | Authentication, authorization, OAuth2, OWASP mapping, HTTPS, DevSecOps, security controls       |
| `docs/Compliance.md`             | Implemented and planned engineering controls for GDPR, NIS2, DORA, and related standards         |
| `docs/implementation-roadmap.md` | Planned features and future direction                                                           |

---

# Roadmap

The long-term goal is to expose the same business layer through every major API paradigm, with production-grade observability and deployment.

## Current (v1.0 — Shipped ✅)

* REST API
* SOAP API (contract-first, XSD → JAXB2)
* OAuth2 + JWT authentication
* Optimistic locking & idempotency
* Multi-database support (H2, PostgreSQL, SQLite)
* Rate limiting & session isolation

## Tier 0 — Protocol Completeness (Planned)

* **GraphQL** — Query language, batch resolvers to prevent N+1
* **gRPC** — Binary contracts, HTTP/2 multiplexing, service-to-service
* **WebSockets** — Full-duplex connections, operational cost (sticky sessions, scaling challenges)

## Tier 1 — Search (Planned)

* **Elasticsearch** — Relevance ranking, fuzzy match, faceted search; Postgres remains source of truth

## Tier 2 — Free Public Deployment (Planned)

* **GitHub Pages** — Frontend deployment with CI/CD
* **Free tier backend** — Render, Railway, or similar; includes database

## Tier 3 — Quality & Observability (Planned)

* **SonarQube** — Static analysis and code-quality gating in CI
* **Prometheus + Grafana** — Metrics collection via Spring Boot Actuator; RED method dashboards (Rate/Errors/Duration)

See **docs/implementation-roadmap.md** for details and design rationale.

---

# Security & Testing Philosophy

## Security

* **HTTPS + HSTS** — opt-in TLS with self-signed PKCS12 keystore; HTTP redirects to HTTPS via Tomcat connector
* **OWASP Top 10 reference** — mapped to Spring Security filters and application patterns; CVE scanning on dependencies and Docker images via Trivy + gitleaks
* **No hardcoded secrets** — credentials injected via `.env` (local, gitignored) or GitHub Actions secrets (CI)
* **CORS lockdown** — explicit allow-list (`http://localhost:5173` local, configurable per profile)
* **Default security headers** — `X-Content-Type-Options`, `X-Frame-Options`, `Strict-Transport-Security` via Spring Security's `HeaderWriterFilter`

For detailed security architecture, threat model, and authentication/authorization patterns, see **docs/Security.md**.

## Testing & Coverage

* **80% JaCoCo minimum** — enforced in CI; prevents committing untested code
* **Surefire (unit) → Failsafe (integration)** — fail-fast unit tests gate the integration test pipeline
* **H2 for speed, PostgreSQL for fidelity** — unit tests use in-memory H2; integration tests use PostgreSQL to validate production-equivalent behavior
* **Multi-protocol testing** — integration tests verify REST and SOAP independently; both call the same service layer
* **JUnit 5 + Mockito** — `@DisplayName` test names map to spec requirements; test isolation via `@Profile("test")`

---

# Design Goals

OmniAPI is intended to demonstrate:

* Layered Architecture
* Separation of Concerns
* SOLID Principles
* ACID Transactions
* Secure Authentication
* API Contract Design
* Multi-database Support
* Production-oriented Testing
* DevSecOps Practices
* Extensible Software Design

The Books/Authors domain is intentionally simple so the engineering decisions remain the focus.

---

# Contributing

Contributions, bug reports, and suggestions are welcome.

Please open an issue before submitting significant architectural changes.

---

# License

MIT License.
