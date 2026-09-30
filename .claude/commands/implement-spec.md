Implement the spec: $ARGUMENTS

$ARGUMENTS is a spec file in docs/specs/ (e.g. `0001-user-management-soap.md`).

## 0. Gate
- Read the spec. If Status is not `Approved`, or Open questions is not empty,
  stop and tell me. Do not implement a Draft.
- Check the current git branch. If it is not the spec's branch, stop and tell
  me which branch to create.
- Set Status to `In progress`.

## 1. Plan
Read CLAUDE.md and the files named in the spec's Design. Present a short plan:
files to change, tests to write, order of tasks. If the code makes any part of
the design impossible or clearly worse, stop and propose a spec change instead
of silently deviating. Wait for my approval.

## 2. Implement, task by task
For each task in the spec's Tasks section:
- Write the tests for the requirements it covers first. Each test's
  `@DisplayName` starts with the requirement ID (e.g. "R3: ...").
- Implement until those tests pass.
- Tick the task in the spec.
Follow every CLAUDE.md invariant. Reuse the patterns the spec names.

## 3. Verify
- Run `./mvnw verify`, and `cd frontend && npm run build` if the frontend changed.
- Fix failures until green. Never lower the JaCoCo threshold, and never skip,
  disable or delete tests to get there.
- Confirm every requirement ID in the spec appears in at least one test.
  Fill in the spec's Verification table with the real test names.

## 4. Docs
- Update the docs listed in the spec's section 7, following the one-owner rule.
- Record any deviation from the design, and anything deferred, in the spec's
  Implementation notes.
- Run the checks in .claude/commands/audit-docs.md and fix doc issues it finds.

## 5. Report
Summarize: tasks done, requirement → test mapping, test results, deviations,
deferred items. Leave Status as `In progress`. Do not commit; I review the
diff, set Status to `Done`, and commit.
