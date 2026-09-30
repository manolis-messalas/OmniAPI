Write a spec for: $ARGUMENTS

$ARGUMENTS is a roadmap item ID (e.g. `0c`), or a short description of a change.
If empty, propose the next 🔲 item from the "Build Order" in
docs/implementation-roadmap.md, say why, and wait for my confirmation.

Do not write or change any production or test code.

1. Read CLAUDE.md, docs/specs/README.md, docs/specs/_template/spec-template.md,
   the roadmap item, and the relevant sections of docs/Architecture.md and
   docs/Security.md. Read the source code the change will touch.
2. Check docs/specs/ for an existing spec for this item. If one exists, update
   it instead of creating a new one.
3. Create `docs/specs/NNNN-short-slug.md` from the template, using the next
   free number. Status: Draft.
4. Fill every section:
   - Requirements must be testable, have IDs, and cover REST and SOAP
     separately wherever behaviour could differ.
   - Include error cases, security, idempotency and optimistic locking where
     CLAUDE.md invariants apply.
   - Design must reuse existing patterns and name the class being mirrored.
   - Include at least one real alternative considered.
   - Tasks: small, ordered, tests first.
   - Anything you are unsure about goes in Open questions. Do not guess on
     behaviour, security or data decisions.
5. If the item is too large for one reviewable change (roughly more than a few
   days of work), split it: write the first spec only, and list the follow-up
   specs in its Scope → Out of scope.
6. Add a link to the spec on the roadmap item.
7. Report: the spec path, the requirement count, and the open questions I need
   to answer. Do not set Status to Approved.
