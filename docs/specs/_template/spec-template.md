# NNNN — Title

- **Status:** Draft
- **Roadmap item:** (e.g. 0b-1, link to docs/implementation-roadmap.md)
- **Branch:** feature/NNNN-short-slug
- **Author:** 
- **Last updated:** YYYY-MM-DD

## 1. Context

Why this change exists, in 2–5 sentences. What problem or gap does it close?
Link the invariant, audit finding, or roadmap goal that motivates it.

## 2. Scope

**In scope**
- 

**Out of scope**
- (Anything a reader might reasonably expect but that this spec does not do.)

## 3. Requirements

Each requirement is testable and has an ID. Use the form
"WHEN <condition>, THE SYSTEM SHALL <behaviour>" where it helps.
Cover REST and SOAP separately wherever behaviour could differ.

| ID | Requirement | Protocol |
|----|-------------|----------|
| R1 |             | REST     |
| R2 |             | SOAP     |

### Non-functional requirements

| ID  | Requirement (security, performance, compatibility…) |
|-----|------------------------------------------------------|
| N1  |                                                      |

## 4. Design

### API contract
- REST: method, path, headers, request/response body, status codes.
- SOAP: XSD elements (request/response), fault codes.

### Components
Which classes are added or changed, and their responsibility. Reuse existing
patterns; name the class being mirrored (e.g. "same as `AuthorSOAPController`").

### Data
Schema changes, migrations, seed data.

### Error mapping
| Condition | REST | SOAP |
|-----------|------|------|
|           |      |      |

### Alternatives considered
What else was considered and why it was rejected. This is the part reviewers
and interviewers care about most.

## 5. Tasks

Ordered, each small enough to review on its own. Tests come before or with
the code they cover.

- [ ] T1 
- [ ] T2 

## 6. Verification

| Requirement | Test class / method |
|-------------|---------------------|
| R1          |                     |

Commands that must pass: `./mvnw verify` (and `cd frontend && npm run build`
if the frontend changes).

## 7. Docs to update on completion

- [ ] docs/Architecture.md — section:
- [ ] docs/Security.md — section: (if security-relevant)
- [ ] docs/implementation-roadmap.md — remove or mark the item
- [ ] README.md — only if a user-visible feature changes

## 8. Open questions

Must be empty before `Status: Approved`.

- Q1:

## 9. Implementation notes

Filled in during/after implementation: deviations from the design and why,
things deferred, surprises. Leave empty while Draft.
