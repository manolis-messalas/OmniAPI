Audit docs/ and CLAUDE.md against the source code. Do not edit anything.

Report, with file paths and line references:
1. Claims marked ✅ or "implemented" that the code doesn't support.
2. Facts stated in more than one doc (violates the one-owner rule), and whether the copies disagree.
3. CLAUDE.md invariants the code violates, especially REST/SOAP parity: operations, rate limiting, idempotency and error handling must match on both.
4. Broken cross-references: links to missing files, sections or anchors.
5. Commands in the docs that wouldn't work (e.g. Maven profiles not defined in pom.xml).
6. Code that exists but isn't documented anywhere (new controllers, services, config classes).

Then propose exact edits, grouped by file. For each invariant violation, say whether you'd fix the code or relax the invariant, and why. Keep code fixes separate from doc fixes.