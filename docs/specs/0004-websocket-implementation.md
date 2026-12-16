# 0004 — WebSocket API Implementation

- **Status:** Approve
- **Roadmap item:** 0c (WebSockets), link: [Implementation Roadmap](../implementation-roadmap.md#0c-websockets)
- **Jira:** KAN-15 (placeholder; link to match spec)
- **Branch:** feature/0004-websocket-implementation
- **Author:** Claude
- **Last updated:** 2026-12-15

## 1. Context

OmniAPI currently exposes Book and Author operations via synchronous REST and SOAP. WebSockets add a full-duplex, stateful connection paradigm, enabling real-time event broadcasts (e.g., "book added", "author updated") to all connected clients. This signals architectural depth: understanding the operational cost of stateful connections (sticky sessions, scaling across replicas, broker relays), and implementing a pub/sub pattern that reuses the existing service layer instead of duplicating business logic.

**Proof point (from roadmap):** `spring-boot-starter-websocket` + STOMP, broadcasting a "book added" event to subscribed clients. Discuss the operational cost of scaling WS across multiple replicas (sticky sessions, broker relay).

## 2. Scope

**In scope**
- WebSocket endpoint at `/ws` with STOMP protocol support
- Subscribe channels: `/topic/books` and `/topic/authors` for event broadcasts
- Broadcast events when Book/Author are created, updated, or deleted (via any protocol: REST, SOAP, WebSocket)
- Authentication via JWT token (extracted from WebSocket handshake)
- Rate limiting on WebSocket message sends (defer detailed policy to Future Tier 3 security work)
- Documentation of sticky sessions, session affinity, and multi-instance broker relay requirements
- Test coverage: unit tests for event publishers, integration tests for STOMP message flow

**Out of scope**
- WebSocket support for User management (`/api/auth`, `UserService`) — REST and SOAP only
- GraphQL, gRPC, Elasticsearch (separate Tier 0c+ items)
- Event persistence or history playback (stateless broadcast only; clients begin receiving only after subscription)
- Client-side reconnection / automatic re-subscription (framework default; not explicitly engineered here)
- Pub/Sub broker relay (RabbitMQ, Redis, Kafka) — documented as a future scaling upgrade; initial scope is `SimpleMessageBroker` (single-instance safe, fails hard on replication)

## 3. Requirements

### Functional Requirements

| ID | Requirement | Detail |
|----|-------------|--------|
| R1 | WHEN a client connects to `/ws` over WebSocket, THE SYSTEM SHALL accept a STOMP connection and validate the JWT bearer token from the `Authorization` header (or fallback to the HTTP session if present, for OAuth2 flow compat). Missing/invalid token THEN reject with STOMP receipt/error. | Stateful connection lifecycle |
| R2 | AFTER a successful STOMP connection, clients MAY subscribe to `/topic/books` to receive all Book-related events (create, update, delete, borrow). | Subscription channel |
| R3 | AFTER a successful STOMP connection, clients MAY subscribe to `/topic/authors` to receive all Author-related events (create, update, delete). | Subscription channel |
| R4 | WHEN a Book is created via REST `POST /api/rest/addBook` OR SOAP `CreateBookRequest` OR future WebSocket endpoint, THE SYSTEM SHALL broadcast a JSON event `{ "type": "BOOK_CREATED", "book": {...}, "timestamp": "ISO-8601" }` to all subscribers of `/topic/books`. | Event fan-out |
| R5 | WHEN a Book is updated via REST `PUT /api/rest/books/{id}` OR SOAP `UpdateBookRequest` OR WebSocket, THE SYSTEM SHALL broadcast `{ "type": "BOOK_UPDATED", "book": {...}, "version": N, "timestamp": "..." }` to all `/topic/books` subscribers. | Event fan-out |
| R6 | WHEN a Book is deleted via REST `DELETE /api/rest/books/{id}` OR SOAP OR WebSocket, THE SYSTEM SHALL broadcast `{ "type": "BOOK_DELETED", "bookId": N, "timestamp": "..." }` to all `/topic/books` subscribers. | Event fan-out |
| R7 | WHEN a Book is borrowed via REST `POST /api/rest/books/{id}/borrow` OR SOAP `BorrowBookRequest` OR WebSocket, THE SYSTEM SHALL broadcast `{ "type": "BOOK_BORROWED", "bookId": N, "userId": N, "remainingBooks": M, "timestamp": "..." }` to all `/topic/books` subscribers. | Event fan-out (stock update) |
| R8 | WHEN an Author is created via REST OR SOAP OR WebSocket, THE SYSTEM SHALL broadcast `{ "type": "AUTHOR_CREATED", "author": {...}, "timestamp": "..." }` to all `/topic/authors` subscribers. | Event fan-out |
| R9 | WHEN an Author is updated via REST OR SOAP OR WebSocket, THE SYSTEM SHALL broadcast `{ "type": "AUTHOR_UPDATED", "author": {...}, "version": N, "timestamp": "..." }` to all `/topic/authors` subscribers. | Event fan-out |
| R10 | WHEN an Author is deleted via REST OR SOAP OR WebSocket, THE SYSTEM SHALL broadcast `{ "type": "AUTHOR_DELETED", "authorId": N, "timestamp": "..." }` to all `/topic/authors` subscribers. | Event fan-out |
| R11 | THE WebSocket endpoint SHALL NOT expose User management operations (`createUser`, `deleteUser`, `loadUserByUsername`, `getAllUsers`). User operations remain REST+SOAP only; no WebSocket equivalents. | Explicit exclusion |
| R12 | EVENT payload SHALL include the same DTO structure returned by REST endpoints (e.g., `BookDTO`, `AuthorDTO`) so clients can render updated state immediately without a re-fetch. | Consistency with REST |
| R13 | A client disconnect SHALL remove the WebSocket session from all subscribed topics; subsequent events are not delivered to that client. Reconnection is a new session. | Session lifecycle |
| R14 | WHEN a client reconnects and re-subscribes to `/topic/books` or `/topic/authors`, THE SYSTEM SHALL retrieve and replay all events from the last 24 hours that the client may have missed, then resume live broadcasts. | Event replay / catch-up |
| R15 | EVENT retention: The system SHALL store recent events (last 24 hours) in a time-bound in-memory or database cache (defer implementation choice; in-memory acceptable for single-instance POC). | Event history |
| R16 | WHEN the frontend API type selector switches away from WebSocket (e.g., from WEBSOCKETS to REST or SOAP), THE SYSTEM SHALL close the existing WebSocket connection and unsubscribe from all topics. | Connection lifecycle |
| R17 | WHEN the frontend API type selector switches to WebSocket (e.g., from REST or SOAP to WEBSOCKETS), THE SYSTEM SHALL establish a new WebSocket connection, authenticate, and subscribe to `/topic/books` and `/topic/authors`. | Connection lifecycle |

### Non-functional Requirements

| ID  | Requirement |
|-----|-------------|
| N1  | **Authentication:** JWT tokens extracted from WebSocket handshake must have the same 15-minute TTL and signature validation as REST/SOAP. |
| N2  | **Rate limiting:** WebSocket message sends (client → server) on `/app/*` SHALL be rate-limited per-connection; initial policy: same as SOAP (100 req/min, deferred detailed policy to Tier 3 security work). |
| N3  | **Operational documentation:** Explain sticky sessions (session affinity), why they are required for single-instance deployments, and the upgrade path (RabbitMQ/Redis broker relay for multi-instance). Single-instance default; clarify that multi-instance requires broker relay. |
| N4  | **Connection scalability:** SimpleMessageBroker is not thread-safe across multiple app instances; document this limitation and recommend Spring Cloud Bus / RabbitMQ for horizontal scaling. |
| N5  | **Test coverage:** ≥80% JaCoCo on WebSocket-specific code (event publishers, message handlers). Integration tests use real STOMP client (SockJsClient + StompClient) over Spring Boot test instance. |
| N6  | **Broadcasting atomicity:** An event SHALL NOT be broadcast until the underlying database transaction commits (use Spring's `TransactionSynchronizationManager.registerSynchronization()` to defer broadcast until `afterCommit()`). |
| N7  | **Frontend compatibility:** React client uses `sockjs-client` + `stompjs` libraries to subscribe and handle incoming events; tested on `frontend/npm run dev`. |
| N8  | **Event retention:** Events SHALL be retained for 24 hours in a bounded cache (in-memory `LinkedBlockingDeque` or similar; database storage deferred to future scale-out work). TTL cleanup via scheduled task (similar to `IdempotencyService.cleanupStaleKeys()`). |

## 4. Design

### API Contract

#### WebSocket Endpoint
- **URL:** `ws://localhost:9090/stomp` (dev); `wss://...` over TLS (production)
- **Protocol:** STOMP 1.1 (Streaming Text Oriented Messaging Protocol)
- **Authentication:** Bearer JWT token in `Authorization` header during HTTP handshake (Spring converts to WebSocket upgrade)

#### STOMP Message Flow (Pub/Sub)

**Client Subscribe:**
```
SUBSCRIBE
id: 1
destination: /topic/books
receipt: 1

---

RECEIPT
receipt-id: 1
```

**Server Publish (after Book created):**
```
MESSAGE
destination: /topic/books
content-length: 234
message-id: msg-1

{
  "type": "BOOK_CREATED",
  "book": {
    "id": 123,
    "title": "...",
    "authorId": 1,
    "isbn": "...",
    "remainingBooks": 5,
    "version": 1
  },
  "timestamp": "2026-12-15T14:30:00Z"
}
```

**Client Unsubscribe:**
```
UNSUBSCRIBE
id: 1
receipt: 2
```

#### Event Storage & Replay

**Mechanism:**
1. When an event is published, `WebSocketEventStore` stores it in a bounded in-memory cache (e.g., `LinkedBlockingDeque` with max size 1000 or 10000 events).
2. Each cache entry includes: `{ type, payload, timestamp }`.
3. When a client subscribes to `/topic/books` or `/topic/authors`, the client sends a header or parameter indicating its "last known timestamp" (optional; if omitted, only live events). The backend queries `WebSocketEventStore.getEventsSince(topic, timestamp)` and sends cached events matching that criteria before subscribing to live messages.
4. A scheduled task (`@Scheduled`) runs daily (or on-demand via `/admin/websocket/cleanup`), removing events older than 24 hours via `WebSocketEventStore.cleanupStaleEvents()`.

**Example flow:**
```
Client A connects, subscribes to /topic/books, receives live events for 1 hour, disconnects.
[1 hour passes; events accumulate in cache]
Client A reconnects, subscribes to /topic/books with lastTimestamp = "1 hour ago".
Server sends cached events from last 24h matching that timestamp range.
Client A is now caught up and receives subsequent live events.
```

**Limitations:**
- In-memory cache loses events on application restart (acceptable for portfolio/POC scope).
- 24-hour TTL means very old reconnects (>24h) will not receive their full history.
- If event volume exceeds cache capacity, oldest events are dropped (bounded deque auto-evicts).
- Future scale-out: Kafka, EventStore, or database for persistent event log.

#### Message Structure (JSON)

All events follow this envelope:
```json
{
  "type": "BOOK_CREATED|BOOK_UPDATED|BOOK_DELETED|BOOK_BORROWED|AUTHOR_CREATED|AUTHOR_UPDATED|AUTHOR_DELETED",
  "book": { /* BookDTO or null */ },
  "author": { /* AuthorDTO or null */ },
  "bookId": 123,
  "authorId": 456,
  "userId": 789,
  "remainingBooks": 5,
  "version": 1,
  "timestamp": "2026-12-15T14:30:00Z"
}
```

**Event-specific payloads:**
- `BOOK_CREATED`, `BOOK_UPDATED`: include full `book` DTO
- `BOOK_DELETED`: include `bookId` only
- `BOOK_BORROWED`: include `bookId`, `userId`, `remainingBooks`
- `AUTHOR_CREATED`, `AUTHOR_UPDATED`: include full `author` DTO
- `AUTHOR_DELETED`: include `authorId` only

### Components

#### Backend Classes Added/Changed

**New classes:**
- `api/websocket/WebSocketConfig.java` — `@Configuration` for STOMP message broker setup (mirrors `WebMvcConfig`, `SecurityConfig` pattern)
- `api/websocket/WebSocketAuthenticator.java` — extracts JWT from handshake, validates, sets `Principal` in WebSocket session
- `service/WebSocketEventPublisher.java` — `@Component` with methods `publishBookCreated(BookDTO)`, `publishBookUpdated(BookDTO)`, etc.; uses `SimpMessagingTemplate.convertAndSend()` to `/topic/books` and `/topic/authors`
- `api/websocket/WebSocketExceptionHandler.java` — handles authentication failures, rate-limit violations, marshalling errors
- `service/WebSocketEventStore.java` — `@Component` managing in-memory event cache (bounded deque per topic, TTL cleanup); methods: `storeEvent(type, payload)`, `getEventsSince(topic, timestamp)`, `cleanupStaleEvents()` (scheduled daily)

**Modified classes:**
- `service/BookService.java` — after successful `save()` transaction, inject `WebSocketEventPublisher` and call `publisher.publishBookCreated(dto)` (wrapped in `TransactionSynchronizationManager.registerSynchronization()` to defer until commit)
- `service/AuthorService.java` — same pattern for author events
- `service/BorrowService.java` — publish `BOOK_BORROWED` event after borrow succeeds
- `api/rest/BooksRESTController.java` — no changes needed; broadcasting happens in service layer (reused by REST, SOAP, WebSocket)
- `api/soap/BookSOAPController.java` — no changes needed; same broadcast happens in service (protocol-agnostic)
- `security/SecurityConfig.java` — add `/stomp` path matcher for JWT authentication (similar to `/api/rest/**` and `/api/ws`)

**Rate limiting:**
- `security/RateLimitFilter.java` — extend to WebSocket handshake path (`/stomp`), or defer to Spring-WS / STOMP framework layer (TBD during impl; initial scope: document that rate limiting is a future refinement)

#### XSD / SOAP — No Changes
WebSocket is not exposed through SOAP; User operations never surface over WebSocket. No SOAP schema changes needed.

#### Frontend
- `frontend/src/api/websocketApi.js` (new) — setup `SockJsClient`, `StompClient`, subscribe to `/topic/books` and `/topic/authors`, dispatch Redux actions / React Context updates on new messages
- `frontend/src/pages/AdminPage.jsx` — render a live feed / notification pane showing incoming events (design deferred to future UI spec; initial scope: plumb the events through the app layer)
- `frontend/vite.config.js` — ensure `/stomp` is proxied to backend (like `/api`)

### Error Mapping

| Condition | STOMP Frame | HTTP (if applicable) |
|-----------|-----------|----------------------|
| Missing JWT token | RECEIPT with `message: "Unauthorized: missing token"` → server closes frame | 401 during handshake |
| Invalid/expired JWT | RECEIPT with error → close | 401 during handshake |
| Rate limit exceeded | RECEIPT with error → continue session but defer msg | 429 (defer detail) |
| Marshalling error (bad JSON) | ERROR frame, close connection | N/A (WebSocket; not HTTP) |
| Subscription to unauthorized topic (future) | ERROR frame, stay connected | N/A |

### Alternatives Considered

**A1: Pure WebSocket (without STOMP)**
- **Rejected:** Raw WebSocket requires manual frame parsing, subscription tracking, broker relay management. STOMP provides all this out-of-the-box + multi-language client library support (JavaScript, Java, Python, etc.). STOMP is heavier but future-proof; pure WebSocket is simpler for one-off endpoints but doesn't scale to 5+ topics.

**A2: Server-Sent Events (SSE) instead of WebSocket**
- **Rejected:** SSE is unidirectional (server → client only). WebSocket is bidirectional. While a proof-of-concept broadcast could use SSE, it cannot support future interactive commands (e.g., client requests to filter events, paginate, acknowledge). WebSocket is the right tool for the two-way communication thesis.

**A3: Kafka for event streaming (instead of RabbitMQ)**
- **Rejected:** Initial scope is `SimpleMessageBroker`. Future upgrade (Section 4 "Out of scope") will evaluate Kafka vs RabbitMQ vs Redis for multi-instance broker relay. Kafka is a production choice; too heavy for the POC scope. Deferred.

**A4: GraphQL subscriptions (instead of STOMP)**
- **Rejected:** GraphQL subscriptions are a separate roadmap item (0d); this spec is STOMP-only. Both are valid pub/sub transports; they are orthogonal and can coexist (GraphQL subscriptions over WebSocket, or REST+SOAP+WebSocket+GraphQL as a poly-protocol stack). Keep them separate for modularity.

## 5. Tasks

- [ ] T1: Create `WebSocketConfig.java` with `StompBrokerRelayMessageBroker` (single-instance `SimpleMessageBroker` for now) and `@StompEndpoint("/stomp")`
- [ ] T2: Create `WebSocketAuthenticator.java` to extract JWT from handshake and validate
- [ ] T3: Create `WebSocketEventStore.java` with in-memory bounded cache (`LinkedBlockingDeque` per topic), `storeEvent()`, `getEventsSince()`, `cleanupStaleEvents()`
- [ ] T4: Create `WebSocketEventPublisher.java` with methods for each event type (`publishBookCreated`, `publishBookUpdated`, `publishBookDeleted`, `publishBookBorrowed`, `publishAuthorCreated`, `publishAuthorUpdated`, `publishAuthorDeleted`); each method calls `WebSocketEventStore.storeEvent()` before `SimpMessagingTemplate.convertAndSend()`
- [ ] T5: Create `WebSocketExceptionHandler.java` to handle auth/rate-limit/marshalling errors
- [ ] T6: Create STOMP message handler (`@MessageMapping("/subscribe")` or similar) to replay cached events on new subscription with optional `lastTimestamp` parameter
- [ ] T7: Modify `BookService` to inject `WebSocketEventPublisher` and call `publishBookCreated()` / `publishBookUpdated()` / `publishBookDeleted()` after transaction commit
- [ ] T8: Modify `AuthorService` similarly for author events
- [ ] T9: Modify `BorrowService` to publish `publishBookBorrowed()` after borrow succeeds
- [ ] T10: Update `SecurityConfig` to include `/stomp` in JWT auth chain (or defer rate limiting to later; clarify during implementation)
- [ ] T11: Write unit tests for `WebSocketEventStore` (bounded cache, TTL, cleanup)
- [ ] T12: Write unit tests for `WebSocketEventPublisher` (mock `SimpMessagingTemplate` and `WebSocketEventStore`)
- [ ] T13: Write unit tests for `WebSocketAuthenticator` (mock JWT validation)
- [ ] T14: Write integration test `WebSocketMessagingIT` — connect via STOMP, subscribe to `/topic/books`, create a book via REST, assert event received
- [ ] T15: Write integration test `WebSocketReplayIT` — store events, disconnect, reconnect with lastTimestamp, assert cached events replayed
- [ ] T16: Create `frontend/src/api/websocketApi.js` — `SockJsClient` setup, `StompClient` connect, subscription handlers with lastTimestamp tracking
- [ ] T17: Create `frontend/src/hooks/useWebSocketEvents.jsx` (React hook) to subscribe to WebSocket events and update React state; hook SHALL listen to `apiType` changes and close/reconnect WebSocket connection accordingly (close when switching away from WEBSOCKETS, open when switching to WEBSOCKETS)
- [ ] T18: Integrate events into `AdminPage.jsx` (design: plumb events only, no notifications; UI updates data in real-time)
- [ ] T19: Update `frontend/vite.config.js` to proxy `/stomp` to backend
- [ ] T20: Run `./mvnw verify` (all profiles, ≥80% coverage)
- [ ] T21: Run `cd frontend && npm run build` to verify frontend build succeeds

## 6. Verification

| Requirement | Test class / method |
|-------------|---------------------|
| R1–R3 | `WebSocketAuthenticatorTest` (unit: mock JWT, verify Principal set); `WebSocketMessagingIT` (integration: real STOMP client, handshake, subscription) |
| R4–R10 | `WebSocketMessagingIT` (integration: create/update/delete book via REST, assert STOMP message received on `/topic/books` with correct payload); same for Authors |
| R12 | `WebSocketEventPublisherTest` (unit: mock `SimpMessagingTemplate`, verify payload matches `BookDTO` / `AuthorDTO` structure) |
| R13 | `WebSocketMessagingIT` (disconnect client, create another book, assert previous client does NOT receive it) |
| R14–R15 | `WebSocketReplayIT` (integration: store events, disconnect, reconnect with `lastTimestamp`, assert cached events replayed); `WebSocketEventStoreTest` (unit: bounded cache, TTL cleanup) |
| R16–R17 | Frontend integration test (manual or E2E): switch API type from REST to WEBSOCKETS, assert connection opens; switch to SOAP, assert connection closes |
| N1 | `WebSocketAuthenticatorTest` — reuse JWT validation from `BearerTokenAuthenticationFilter` |
| N5 | JaCoCo report: ≥80% on `api/websocket/` package |
| N6 | `WebSocketEventPublisherTest` — mock `TransactionSynchronizationManager`, verify `registerSynchronization()` called before `convertAndSend()` |

**Commands that must pass:**
```bash
cd backend
./mvnw verify                                    # H2 (default)
./mvnw verify -Dspring.profiles.active=postgres # PostgreSQL
./mvnw verify -Dspring.profiles.active=sqlite   # SQLite
cd frontend
npm run build
```

**Key test cases:**
- `WebSocketMessagingIT::testSubscribeAndReceiveBookCreatedEvent()` — connect, subscribe, POST a book via REST, assert STOMP message
- `WebSocketMessagingIT::testEventAfterTransactionCommit()` — event delivery only after commit (rollback = no event)
- `WebSocketMessagingIT::testDisconnectRemovesSession()` — after disconnect, no events delivered
- `WebSocketReplayIT::testReplayMissedEventsOnReconnect()` — store events, disconnect, reconnect with lastTimestamp, assert replayed events delivered
- `WebSocketReplayIT::testReplayWithoutTimestamp()` — reconnect without lastTimestamp, assert only live events (no replay)
- `WebSocketReplayIT::testReplayBoundedByTTL()` — events older than 24h are not replayed even if lastTimestamp asks for them
- `WebSocketAuthenticatorTest::testMissingJWT()` — handshake without token fails
- `WebSocketAuthenticatorTest::testExpiredJWT()` — expired token fails
- `WebSocketEventPublisherTest::testPublishIncludesFullDTO()` — verify payload structure
- `WebSocketEventStoreTest::testBoundedCacheEviction()` — after max events, oldest are dropped
- `WebSocketEventStoreTest::testCleanupStaleEvents()` — events >24h old are removed

## 7. Docs to update on completion

- [ ] docs/Architecture.md — new section: "WebSocket & Real-Time Events" (endpoint, STOMP protocol, event types, session lifecycle)
- [ ] docs/Architecture.md — section: "Design Patterns" → add "Pub/Sub (Event Publishing)" subsection
- [ ] docs/Security.md — add WebSocket authentication to "Active filter chains" diagram; note JWT validation parity with REST
- [ ] docs/implementation-roadmap.md — mark 0c as ✅ or link to 0004 spec; note that multi-instance scaling (broker relay) remains future work (Tier 0d+)
- [ ] README.md — mention WebSocket endpoint in "API Paradigms" callout (if README mentions REST/SOAP)

## 8. Open Questions

None — all clarifications received from user:
1. Rate limiting: per-connection
2. Event playback: YES — reconnecting clients should receive missed events (requires event log + replay mechanism)
3. Frontend UI: plumb events only, no notifications; WebSockets same endpoints as REST/SOAP
4. Multi-instance scaling: not in scope for this spec
5. User-specific events: future capability

## 9. Implementation Notes

(Leave empty until implementation begins.)
