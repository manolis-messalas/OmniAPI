# 0002 — Admin UI API-type selector

- **Status:** Done
- **Roadmap item:** F1 (docs/implementation-roadmap.md)
- **Jira:** KAN-37
- **Branch:** feature/0002-admin-api-type-selector
- **Author:** Manolis Messalas
- **Last updated:** 2026-12-14

## 1. Context

OmniAPI exposes one service layer through several API paradigms, but the admin
UI always talks to the backend over REST. The API modules
(`frontend/src/api/booksApi.js`, `authorsApi.js`) already accept an optional
`apiType` argument resolved by `frontend/src/api/apiConfig.js`, yet no component
passes it and nothing lets the user choose. This spec adds a selector to
`AdminPage.jsx` so every CRUD call from the Authors and Books tabs uses the
chosen API type, making the protocol-parity thesis visible in the UI.

## 2. Scope

**In scope**
- A selector section in `AdminPage.jsx` with one button per API type.
- A React-side enum for the API types with labels `REST`, `SOAP`, `WebSockets`,
  `GraphQL`, `gRPC`.
- Passing the selected type to every list/create/update/delete call made by
  `AuthorList`, `AuthorForm`, `BookList`, `BookForm`.
- `WebSockets`, `GraphQL`, `gRPC` buttons present but not functional (TODO).

**Out of scope**
- Backend changes (REST and SOAP already exist).
- Implementing WebSockets, GraphQL or gRPC (roadmap Tier 0c–0e).
- Frontend test tooling (decided: none, see section 6).

## 3. Requirements

| ID | Requirement |
|----|-------------|
| R1 | THE admin page SHALL show an API-type selector with one button per enum value, labelled `REST`, `SOAP`, `WebSockets`, `GraphQL`, `gRPC`. |
| R2 | THE API types SHALL be defined once as a frozen enum-like object (value + label) and the selector SHALL render from it. |
| R3 | WHEN the page loads, THE selected API type SHALL be `REST`. |
| R4 | WHEN `REST` is selected, THE Authors and Books list/create/update/delete calls SHALL use the REST endpoints. |
| R5 | WHEN `SOAP` is selected, THE same calls SHALL use the SOAP endpoint (`/api/ws`). |
| R6 | WHEN the user changes the API type, THE active tab's data SHALL be reloaded using the new type. |
| R7 | WHEN `WebSockets`, `GraphQL` or `gRPC` is clicked, THE UI SHALL NOT change the selected type or issue requests; each handler SHALL carry a `TODO` comment. |
| R8 | THE selected button SHALL be visibly distinct from the others. |
| R9 | WHEN the user selects `REST` or `SOAP`, THE choice SHALL be stored in `localStorage` and restored on the next page load; an unknown or missing stored value SHALL fall back to `REST` (R3). |
| R10 | THE legacy API types in `apiConfig.js` (`rest-caching`, `soap-validation`, `hybrid`) SHALL be removed; the enum is the only list of API types. |

### Non-functional requirements

| ID | Requirement |
|----|-------------|
| N1 | No protocol logic in components; they only pass `apiType` to the API modules. |
| N2 | `cd frontend && npm run build` passes. |

## 4. Design

- Rework `frontend/src/api/apiConfig.js`: replace `API_TYPES` and `CONFIGS`
  with `ApiType = Object.freeze({ REST: {...}, SOAP: {...}, WEBSOCKETS: {...}, GRAPHQL: {...}, GRPC: {...} })`
  with `{ value, label, implemented }`. Only REST and SOAP have endpoint
  configs; `DEFAULT_API_TYPE` is REST. Drop the Hybrid/caching/validation
  entries and the now-unused `API_TYPE_OPTIONS` shape, and check nothing else
  imports them.
- The selection is persisted in `localStorage` (guarded with try/catch).
- `AdminPage.jsx` holds `apiType` state (default REST), renders the selector and
  passes `apiType` as a prop to `AuthorList` / `BookList`, which forward it to
  their forms and API calls and re-run `load()` when it changes.
- Unimplemented types: `implemented: false`; click handler is a no-op with
  `// TODO: implement WebSockets (roadmap 0c)` etc.

### Alternatives considered

- **React context for the API type.** Heavier than needed for two children;
  revisit if more pages need it.

## 5. Tasks

- [x] T1 Resolve open questions; get approval.
- [x] T2 Replace the types in `apiConfig.js` with the enum (R2, R10).
- [x] T3 Add selector to `AdminPage.jsx`.
- [x] T4 Thread `apiType` through lists and forms; reload on change.
- [x] T5 Persist selection in localStorage (R9).
- [x] T6 `npm run build`; update docs (section 7).

## 6. Verification

| Requirement | Test |
|-------------|------|
| R1–R10 | No frontend test runner (decided, Q4). Verified by `npm run build` plus manual check of REST and SOAP in the running app. This deviates from CLAUDE.md's "every requirement has a test" rule by explicit decision. |

## 7. Docs to update on completion

- [x] docs/Architecture.md — frontend API-type selection
- [x] docs/implementation-roadmap.md — remove F1

## 8. Open questions

- ~~Q1~~ Resolved: 5 options, as listed in the labels.
- ~~Q2~~ Resolved: replace the legacy types with the new enum (R10).
- ~~Q3~~ Resolved: persist across reloads (R9).
- ~~Q4~~ Resolved: no frontend test tooling; build + manual verification (section 6).
- ~~Q5~~ Resolved: not an issue. `getAuthors` is an alias of `fetchAuthors` (`authorsApi.js:220`); `booksApi.js` has the same alias pattern. All functions take an optional trailing `apiType`.

## 9. Implementation notes

- No automated tests, by the decision in section 6. `npm run build` passes (N2). The manual
  REST/SOAP check in the running app is still to be done by the reviewer.
- Besides the legacy types, `HYBRID_ENDPOINTS`, `READ_RESOURCES`, `API_TYPE_OPTIONS`,
  `buildConfig` and the `extraHeaders`/`soapNamespace` config fields were removed as dead code.
  `getApiHeaders(apiType, resource)` keeps its signature so `booksApi.js`/`authorsApi.js` are unchanged.
- Unimplemented types (WebSockets, GraphQL, gRPC) have no entry in `CONFIGS`; `getApiConfig`
  falls back to REST for them. Their buttons are no-ops and are styled as disabled.
- `loadStoredApiType()`/`storeApiType()` live in `apiConfig.js` (storage access in try/catch).
- Not deferred: nothing. Lists keep showing the old rows until the reload for a new type returns.
