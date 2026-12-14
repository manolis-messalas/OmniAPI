# Specs

Every non-trivial change starts as a spec in this folder. The spec is the
contract: code is written to satisfy it, tests prove it, and review checks
against it.

## Lifecycle

| Status        | Meaning                                                        | Who moves it     |
|---------------|----------------------------------------------------------------|------------------|
| `Draft`       | Being written. Open questions allowed.                          | Claude / author  |
| `Approved`    | Requirements and design reviewed. No open questions left.       | Human only       |
| `In progress` | Implementation underway on a feature branch.                    | Claude           |
| `Done`        | All requirements have passing tests; docs updated; merged.      | Human only       |
| `Superseded`  | Replaced by a newer spec (link to it).                          | Human only       |

Only a human moves a spec to `Approved` or `Done`. That is the review gate.

## Naming

`NNNN-short-slug.md`, numbered in creation order, never reused.
Example: `0001-user-management-soap.md`.

The roadmap item that a spec implements links to it, and the spec links back.

## Traceability

Each requirement has an ID (`R1`, `R2`, …). Every requirement must be covered
by at least one test, and the test references the ID in its `@DisplayName`,
e.g. `@DisplayName("R3: duplicate idempotency key returns SOAP client fault")`.
`/audit-docs` checks that every requirement in a `Done` spec has a test.

## Relation to other docs

- `implementation-roadmap.md` says **what** is planned and in which order.
- `specs/` says **exactly what "done" means** for one item.
- `Architecture.md` / `Security.md` describe **what exists** after a spec ships.

Specs are kept after they ship, as the decision record. They are not updated
to track later changes; a later change gets its own spec.

## Workflow

1. `/spec <roadmap item>` drafts a spec from the template.
2. Human reviews, answers open questions, sets `Status: Approved`.
3. `/implement-spec <spec file>` implements it on a branch.
4. Human reviews the diff, sets `Status: Done`, merges.
