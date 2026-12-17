# Technical Specification — liquibase-ui (v9 / Rollback SQL per changeset)

| Field      | Value                                      |
|------------|--------------------------------------------|
| Version    | docs/v9                                    |
| Builds on  | [docs/v7/TECH.md](../v7/TECH.md) §9.3, §11 |
| Source PRD | [PRD.md](./PRD.md)                         |
| Plan       | [PLAN.md](./PLAN.md)                       |

TECH is the implementation authority for v9. If PLAN.md and this file disagree, this file wins and
the disagreement is flagged to the user.

## 1. Current state (read from the code, 2026-12-16)

- `core.service.RollbackService.scope(connectionId, target)` returns `List<RollbackCandidate>`
  (`identifier`, `rollbackDefined`, `rollbackSupported`), newest first.
- `RollbackService.RollbackCandidateReader` and `RollbackService.RollbackPreviewGenerator` are the
  two functional ports; both are implemented by
  `engine.liquibase.execution.LiquibaseRollbackAdapter`.
- The adapter reads applied changesets through Liquibase's history service (never SQL against the
  tracking table) and builds the preview by capturing the `rollback-sql`, `rollback-count-sql` or
  `rollback-to-date-sql` command output for the whole target.
- The identifier is `changeLog::id::author`.

## 2. Design

### 2.1 New core port

```java
// core/service/RollbackService.java (same style as the two existing functional ports)
@FunctionalInterface
public interface RollbackSqlReader {
  /** Redacted rollback SQL per applied changeset in scope, keyed by candidate identifier. */
  Map<String, String> read(ConnectionId connectionId, RollbackTarget target);
}
```

- `RollbackService` gains `scopeWithSql(connectionId, target)` returning
  `List<RollbackCandidateSql>` (`RollbackCandidate candidate`, `Optional<String> sql`,
  `Optional<ErrorCode> error`), or a new `sql` component on `RollbackCandidate` if that keeps
  existing callers and tests unchanged. Decide in Task 1; prefer the additive method.
- Candidates that are not defined or not supported get no SQL. The service does not call the reader
  for them.
- Redaction: the adapter returns text already passed through `RedactionSanitizer.redact`, matching
  `PreviewSqlSection`'s rule that only redacted text reaches the UI.

### 2.2 Engine adapter

Implement the port in `engine.liquibase.execution` (a new class next to
`LiquibaseRollbackAdapter`, or a new method on it if the class stays under the size guardrail).
Two candidate methods; **Task 1 was a spike to pick one** (result and a third candidate in §2.4,
decision: method 1):

1. **Per-change statements.** For each covered `ChangeSet`, use the explicit rollback changes when
   present, else each change's automatic rollback, convert to SQL through Liquibase's SQL generator
   for the connection's `Database`. Pro: one pass, no extra commands. Con: reimplements part of
   what `rollback-sql` does; risk of drift from the whole-target preview.
2. **Command diff.** Run `rollback-count-sql` for N = 1..k and take the difference between
   consecutive outputs. Pro: SQL comes from the same command as the preview. Con: k commands.

Whichever is chosen, AC-V9-2 (joined per-changeset SQL equals the whole-target preview) is the
test that proves it.

Rules inherited from v1–v7 and unchanged:

- Liquibase is the SQL source; no hand-written rollback SQL.
- Read-only: no execute, no writes to tracking tables, no changelog edits.
- Uses `LiquibaseCommandRunner.run(...)` with the target's tracking and lock tables, so connection
  handling, isolated driver loading and the `ConnectionOperationLock` rules stay as they are for
  the existing read.
- Failures map through the existing classifier to `CoreException(ErrorCode, ...)`; a failure for
  one changeset is returned as that entry's error, not thrown for the whole list.

### 2.3 App

- `RollbackView` (and its row component) calls the new core method from `BackgroundTasks`, never
  on the UI thread, and updates rows in `UI.access`.
- Each supported row gets a `CodeBlock` (`new CodeBlock(sql).withCopyButton(...)`) under the file
  path line; unsupported rows keep the current warning.
- Rows render first with the existing data and fill in SQL when it arrives, so the screen stays
  usable while SQL loads.
- New i18n keys go to `messages_en.properties` only (copy label, loading text, per-row error text).
- No inline styles, no literal colors; reuse `lbui-code` styles.
- `RollbackView` is already 207 lines. Put the row rendering in its own class instead of growing
  the view (guardrail fails above 250).

### 2.4 Spike result (Task 1, 2026-12-16)

Run on H2 (2.4.240) with Liquibase 4.32.0 in a scratch harness outside the repo (nothing merged).
Fixture: six changesets with automatic rollback, explicit rollback, a multi-change changeset, an
explicit rollback that contains a URL with credentials, and one `INSERT` with no rollback. Applied one
by one so tag and date targets are real. "Equal" means the joined per-changeset SQL equals the
whole-target preview, ignoring comments, blank lines and the lock/unlock statements that wrap the
whole-target output.

| Method                                   | Equals preview (count, tag) | One row has no rollback        | 200 applied changesets | Writes |
|------------------------------------------|-----------------------------|--------------------------------|------------------------|--------|
| A. Per-change statements (§2.2 method 1) | yes, **only if** it adds the tracking-table `DELETE` | other rows still get SQL | 26 ms          | none   |
| B. `rollback-count-sql` N=1..k, diff     | yes                         | **every row fails**            | ~1.9 s for 40 rows; grows quadratically (k commands, each re-reads history) | none   |
| C. One whole-target command, split on the `-- Rolling Back ChangeSet:` marker (not in §2.2) | yes (by construction) | **every row fails** | 105 ms | none   |

- Date target: not run separately. The date command shares the same output shape as count and tag,
  and the per-row SQL does not depend on how the scope was chosen. AC-V9-2 still covers count, tag
  and date in the Task 3 test.
- A also matched the preview for a changeset with `modifySql` and one with an empty `rollback`
  block (the preview did not apply the visitor to rollback SQL either).
- Write check: tracking-table rows and the column set of every table were identical before and
  after all three methods ran.

**Decision: method A.** Reasons:

1. B and C call a Liquibase command for the whole target, and that command aborts when any covered
   changeset has no rollback. Showing the SQL for the supportable rows next to a warning on the
   unsupported one (FR-V9-02, FR-V9-05) is only possible with A. It is also the common case: the
   newest changeset is often the one without a rollback.
2. A is one pass and cheap, so **no cap** and no extra commands (Open question 1). SQL is still
   filled in after the rows render (§2.3), because on a real database some changes read metadata
   while generating rollback statements.
3. B is quadratic and is rejected.

How A must be built so it does not drift (AC-V9-2 is the guard):

- Explicit rollback changes win; otherwise the changeset's changes in **reverse order**, each through
  `generateRollbackStatements(database)`. This mirrors `ChangeSet.rollback`.
- Append Liquibase's own `RemoveChangeSetRanStatusStatement` for the changeset. Without it the
  per-row SQL is not what the preview runs (the preview contains that `DELETE`). It is generated,
  never executed.
- Convert statements with `SqlGeneratorFactory` for the connection's `Database`; nothing is
  executed. Lock/unlock statements are not part of a row.
- Per-row failure becomes that row's error; it does not fail the list.
- If a later Liquibase upgrade or a construct we did not test makes A diverge from the preview, the
  fallback is C for scopes where every row is supported, and A only for the rest. Not needed now.

**Consequences for earlier sections (confirm before Task 2):**

- §2.1 says the service does not call the reader for unsupported candidates. The reader takes the
  whole target, so the adapter skips them itself (it already computes `rollbackDefined` and
  `rollbackSupported`). The service still must not show SQL for them.
- §2.1's port returns `Map<String, String>`, which cannot carry a per-row error (§2.2, PRD
  FR-V9-05). Proposed: `Map<String, RollbackSqlResult>` where a result is either redacted SQL or an
  `ErrorCode`. Task 2 decides the exact type.
- PRD FR-V9-03 and AC-V9-2 say "apart from comments and blank lines". The whole-target preview also
  contains lock and unlock statements, so the comparison rule also excludes those. Wording gap in the
  PRD only; no behavior change.
- `liquibase-ui-engine` has no H2 test dependency today (only Testcontainers; the parent POM already
  manages `h2.version`). Task 3's H2 test needs `com.h2database:h2` at test scope in
  `liquibase-ui-engine/pom.xml`, which Task 3's file list does not include.
- Secret check: the fixture's URL with credentials (`jdbc:postgresql://admin:hunter2@db/app`) is
  present, unredacted, in every method's raw output. Redaction at the adapter boundary is therefore
  required, not optional (AC-V9-3). Whether `RedactionSanitizer` covers a credentialed URL inside an
  SQL comment is checked in Task 3.
- Unrelated and left alone: `LiquibaseRollbackAdapter.candidate()` treats an explicit empty
  `rollback` block as "no rollback" when it has no automatic inverse, while Liquibase accepts it
  (the preview emits only the tracking `DELETE`). Such a row would show no SQL.

## 3. Tests

| Test                                   | Module | Proves                                                       |
|----------------------------------------|--------|--------------------------------------------------------------|
| `RollbackSqlAdapterTest` (H2)          | engine | AC-V9-1, AC-V9-2, AC-V9-4, count, tag and date targets       |
| Redaction test with a secret-like value| engine | AC-V9-3                                                      |
| `RollbackServiceTest` additions        | core   | unsupported candidates get no SQL; reader failure per entry  |
| `RollbackViewTest` additions           | app    | AC-V9-5, AC-V9-6 (browserless, stub reader)                  |
| Architecture guardrails                | app    | AC-V9-7                                                      |

Engine tests that need Docker stay out of the H2 path; H2 is enough for this feature.

## 4. Risks

| Risk                                                         | Mitigation                                                     |
|--------------------------------------------------------------|----------------------------------------------------------------|
| Per-changeset SQL differs from the whole-target preview      | AC-V9-2 test is mandatory; the spike picks the method it passes |
| Slow for many applied changesets                             | Lazy fill-in; cap decided in Open question 1                   |
| Secrets in generated SQL                                     | Redaction at the adapter boundary plus AC-V9-3                 |
| Hidden write during generation                               | AC-V9-4 test asserts tracking tables are unchanged             |
