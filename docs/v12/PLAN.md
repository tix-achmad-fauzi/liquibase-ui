# PLAN — liquibase-ui v12 / Authoring redirect, delete pending changesets, named tags

| Field          | Value                                                                                     |
|----------------|-------------------------------------------------------------------------------------------|
| **Version**    | docs/v12: redirect after authoring, delete pending changesets, promotion tags, tag picker |
| **Builds on**  | [docs/v11](../v11/) (authoring into a stream), [docs/v7](../v7/) (Vaadin server)          |
| **Status**     | Draft, 2026-12-17: decisions D1–D11 agreed; awaiting final approval                       |
| **PRD / TECH** | None (D1). Like v11, this PLAN is the spec; AC1–AC17 below are the acceptance criteria    |

## Context

Requested changes:

1. **Changeset Authoring** (`AuthoringView`): after a successful Generate, the user stays on the
   page
   and sees a badge. They must be **redirected**.
2. **Changelogs** (`ChangelogsView`, `ChangelogCard`, `ChangelogsLoader`): read-only today. Users
   must
   be able to **delete pending (not yet executed) changesets**.
3. **Tags**: the only tag written today is the automatic
   `liquibase-ui/<connection>/<instant>/<operation>` tag after a DDL promotion
   (`UpdateSqlMigrationEngine.runtimeTag`). Users must be able to **set their own tag**, and pick
   existing tags when rolling back.

A first draft also added a SQL authoring format. It was **dropped** (D2).

## Skills (load before building each task)

- Always: `.claude/skills/spring-boot/SKILL.md` (ignore the REST, JPA and OpenAPI chapters) and
  `.claude/skills/design-patterns/SKILL.md` (Strategy: one remove-include operation per master
  format).
- UI tasks (3, 5, 6, 10): `views-and-navigation`, `reusable-components`, `vaadin-layouts`,
  `forms-and-validation`, `data-providers`, `i18n-localization`, `vaadin-aura-design-system`,
  `ui-unit-testing`. Check `ComboBox#setAllowCustomValue`, `ConfirmDialog`, `Notification` and
  `UI.navigate` against the Vaadin 25.3 docs (`vaadin` MCP).
- Test tasks: `jacoco/SKILL.md`.
- Before editing `liquibase-ui-app`: `.claude/skills/vaadin-devloop/SKILL.md`
  (`liquibase-ui-app/AGENTS.md`).

## Decisions (2026-12-17)

| #   | Question                                   | Decision                                                                                                                                                                                |
|-----|--------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| D1  | Write a PRD/TECH for v12?                  | No (same as v11). This PLAN is the spec.                                                                                                                                                |
| D2  | SQL authoring format                       | **Dropped.** Authoring keeps XML and YAML only.                                                                                                                                         |
| D3  | Redirect after Generate                    | On **success only**: a **DDL** changeset goes to **Overview**, a **DML** changeset goes to **Changelogs**, and a success notification is shown there. On failure, stay on Authoring.    |
| D4  | What counts as "pending" for delete        | **Not run anywhere**: no environment's tracking table for that stream records the changeset. If any environment cannot be read, delete is blocked for that stream.                      |
| D5  | Environments with no connection for the LD | **Skipped.** They do not block delete.                                                                                                                                                  |
| D6  | What delete does on disk                   | Removes the changeset's include from the stream master **and** deletes the changeset file. Allowed only when that file holds this one changeset and is included directly by the master. |
| D7  | Who may delete                             | **Every role** (`@PermitAll`, same as Authoring), after a confirm dialog.                                                                                                               |
| D8  | Audit delete?                              | **Yes.** Every delete attempt that passes the confirm dialog writes an audit event (A10).                                                                                               |
| D9  | Where tags are set                         | **Promote DDL page**: an optional **Tag** field. When filled, the promotion writes that tag in place of the automatic `liquibase-ui/...` tag.                                           |
| D10 | Which tracking table a tag goes on         | **DDL only** (`DATABASECHANGELOG`).                                                                                                                                                     |
| D11 | Suggest existing tags on Rollback          | **Yes.** The Rollback "By tag" field becomes a combo box listing the target connection's existing tags, newest first; typing a value is still allowed.                                  |

---

## Summary

**Redirect after authoring.** After a successful Generate, `AuthoringView` opens a success
`Notification` on the `UI` (so it survives the route change) that names the final id, file and
master. It then navigates to `OverviewView` for a DDL changeset, or to `ChangelogsView` for a DML
changeset, because Overview shows DDL only. A failed Generate keeps today's behaviour.

**Delete pending changesets.** The Changelogs page keeps loading both streams from files. After
that,
a second background load reads each environment's status for the selected logical database. It uses
the stream's tracking table (`DATABASECHANGELOG` / `DATABASECHANGELOG_DML`) and reuses
`StatusService` the way `OverviewLoader` does. A changeset row gets a **Delete** button only when
the
changeset is pending in every environment that has a connection, and is in its own file under
`changesets/` that the master includes directly. Delete opens a `ConfirmDialog`. On confirm, a new
`ChangesetDeletionService` re-checks everything under the per-master lock that authoring also uses,
and holds each checked connection's `ConnectionOperationLock` so a promotion cannot run in between.
It removes the include from the master, checks that the master still parses and no longer lists the
changeset, then deletes the file, and restores the master byte for byte on any failure. Every
attempt is audited.

**Promotion tag.** The Promote DDL page gets an optional **Tag** `TextField`. The tag is carried on
the `OperationPlan` and covered by its fingerprint. The engine refuses it at preview time and again
just before the update when the target already has that tag (Liquibase `tag-exists`). After the
update it writes the user's tag instead of the automatic one. Leave the field empty and nothing
changes.

**Tag picker on Rollback.** `DatabaseStateReader.HistoryEntry` gets a nullable `tag` (the engine
already reads Liquibase's `RanChangeSet`, which carries it). A new
`StatusService.tags(connectionId)`
returns the connection's distinct DDL tags, newest first. On Rollback, "By tag" becomes a
`ComboBox<String>` with custom values allowed. Its items are loaded in the background whenever the
target connection changes.

**Divergences from earlier specs.** These are flagged on purpose:

- docs/v7 FR-V7-09 / `ChangelogsView` Javadoc: "Read-only for every role". v12 adds a delete action,
  and the page now reads databases as well as files.
- docs/v11 result flow: the in-page "Valid changelog" badge on success becomes a notification on the
  target page.
- docs/v7 rollback: the by-tag field was free text; it is now a combo box that still accepts free
  text.

## Assumptions

1. **Redirect mechanics.** `Notification` (SUCCESS, 5 s, `authoring.result.notification`) is opened
   first, then `UI.navigate(...)` is called. The step-1 fields need no reset, because the view is
   detached and a later visit builds a new instance.
2. **Pending = `PENDING` everywhere.** For every environment of the project that has a connection
   for the selected logical database, `StatusService.status(connectionId, trackingTable)` must
   report the changeset as `PENDING`. `DEPLOYED`, `CHECKSUM_DRIFT` and `FAILED` all block delete.
   Changesets are matched by the same key (id, author, path) that `OverviewService` uses.
3. **An unreadable environment** (host down, vault locked, missing driver) blocks delete for that
   stream. The card shows a banner naming the environment and the `error.<CODE>` text.
4. **Deletable shape.** All three must hold:
   (a) the changeset's file sits directly in the stream's `changesets/` folder; (b) the master has
   exactly one include whose `file` is `changesets/<name>`, either with
   `relativeToChangelogFile: true` or as the equivalent root-relative path; (c) Liquibase parses
   exactly one changeset from that file.
   Inline changesets in the master, `includeAll` folders and multi-changeset files show no Delete
   button. Their row gets a tooltip that says why.
5. **Master edit for delete** is textual, like v11. The new
   `MasterChangelogEditor.withoutInclude(masterText, relativeFile)` method works like this:
    - **XML:** removes the single `<include …/>` element (and its line, when the element is alone on
      that line) whose `file` attribute matches.
    - **YAML:** removes the single `- include:` list item (the dash line plus its more-indented
      child lines) whose `file:` matches.
    - When there are zero matches, two or more matches, or a shape it does not recognise, it throws
      `CHANGELOG_MASTER_UNSUPPORTED`.
    - **YAML empty list:** if removing the item would leave `databaseChangeLog:` with no items, it
      writes `databaseChangeLog: []` instead.
6. **Delete order and restore.** The steps run in this order:
    1. lock the master;
    2. re-check (Assumptions 2–4);
    3. take the master's bytes;
    4. write the edited master;
    5. validate that the master parses and no longer lists the key;
    6. `Files.delete(file)`.
       If anything fails before step 6 completes, the master is restored byte for byte and the file
       is
       left alone.
7. **Shared master lock.** The per-master `ReentrantLock` map moves out of
   `ChangesetAuthoringService` into a new `@Component MasterChangelogLocks`. Authoring and deletion
   then serialize on the same master.
8. **Connection locks during delete.** The re-check runs while holding
   `ConnectionOperationLock.withLock` for each checked connection. Locks are nested in
   `ConnectionId` UUID order, to avoid deadlocks. This closes the window where a promotion could
   apply the changeset between the check and the delete.
9. **Path containment.** The changeset file is resolved through
   `WorkspaceFolderPicker.requireInside`
   (real path). A symlink out of the root gives `PATH_OUTSIDE_ROOT`.
10. **Audit of delete (D8).** The Audit page lists events per connection of the selected logical
    database (`AuditLoader` → `findByConnection`), so the event is written **once per connection of
    that logical database**:
    - `eventType = CHANGESET_DELETED`, `operationType = CHANGESET_DELETE`;
    - `success` is true, or false with `errorCode` set;
    - `message` reads "Deleted changeset <id> by <author> (<file>) from <master>", with paths
      relative to the project root;
    - `changesetsJson` holds the key, and the project, environment, connection and logical
      database fields are filled in;
    - `actor = OsUserProvider.currentUser()`, the same source `ExecutionService` uses;
    - one shared random `OperationId` per attempt.
      Refusals found by the re-check (`CHANGESET_NOT_PENDING`, `CHANGESET_NOT_DELETABLE`) and
      failures
      are audited as `success = false`. A logical database with no connections gets no audit row
      (the Audit page has nothing to show for it anyway); the delete is still logged at INFO.
      It is written through a new core method, `AuditService.recordChangesetDeletion(...)`, so the
      app
      never builds `AuditEvent` itself. If the audit write itself fails after a successful delete,
      the
      delete stands, an ERROR is logged, and the user sees a warning notification
      (`error.AUDIT_UNAVAILABLE`).
11. **Tag rule.** Trimmed; `^[A-Za-z0-9][A-Za-z0-9._/-]{0,99}$`. Empty means the automatic tag.
    An invalid tag disables Preview and shows a field message. The planner refuses it again with
    `VALIDATION_FAILED`.
12. **Tag on the plan.** `OperationPlan` gets a nullable `promotionTag` component, allowed only for
    `DDL_PROMOTION`. The existing constructors delegate with `null`, so other call sites do not
    change. `OperationFingerprint.fromCore` appends `|TAG:<tag>` when it is set, so changing the tag
    after the preview makes the plan stale.
13. **Tag existence.** During `preview` of a `DDL_PROMOTION` plan with a tag, the engine runs
    Liquibase `tag-exists` against the target and throws `TAG_EXISTS` when the tag is there. During
    `execute` it checks again **before** `update-count`, so the update never runs if the tag cannot
    be written. The preview SQL gets a trailing line `-- liquibase-ui: tag "<tag>" will be applied
    after the update`.
14. **Tag in the audit.** The engine's `ExecutionResult.message` becomes
    `Liquibase update completed; tagged <tag>` (also for the automatic tag). `ExecutionService`
    already records that message.
15. **Tag field placement.** The field sits above the shared `PreviewExecutePanel` on Promote.
    Editing it calls `panel.setPlanner(...)` again, which discards any previewed plan. It is hidden
    for MongoDB targets, which do not go through `UpdateSqlMigrationEngine` promotion.
16. **Tag history.** `HistoryEntry` gets a nullable `tag` component, and the existing 5-argument
    constructor delegates with `null`. `LiquibaseStatusSuppliers` fills it from `ran.getTag()`.
    `StatusService.tags(connectionId)` reads the full DDL history (no limit) and returns the
    distinct
    non-blank tags ordered by `executedAt` descending. Automatic `liquibase-ui/...` tags are
    included.
17. **Rollback combo box.** `ComboBox<String>` with `setAllowCustomValue(true)`, keeping
    `id=rollback-tag`. A custom value sets the value. Items load through `BackgroundTasks` when the
    target connection changes; a newer load cancels the older one. A read failure leaves the list
    empty (free text still works) and is logged at WARN, with no notification. Rollback's
    tag-not-found check (`LiquibaseRollbackAdapter`) is unchanged.

## Impact analysis

### Files to be created

| File                                                                                                  | Purpose                                                                                                                                                                           |
|-------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/service/MasterChangelogLocks.java`          | `@Component`: one `ReentrantLock` per master real path; `<T> T withLock(Path master, Supplier<T>)`. Shared by authoring and deletion (A7).                                        |
| `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/service/ChangesetDeletionService.java`      | `deletability(root, project, logicalDatabase)` → per stream: deletable keys plus a blocking reason; `delete(root, project, logicalDatabase, stream, key)` (A2–A10). Blocking I/O. |
| `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/changelogs/DeletabilityLoader.java`    | Background load of environment statuses for both streams; feeds the cards (keeps `ChangelogsLoader` file-only).                                                                   |
| `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/changelogs/DeleteChangesetDialog.java` | `ConfirmDialog` naming the changeset id, author and file; confirm runs the delete via `BackgroundTasks`.                                                                          |
| `liquibase-ui-app/src/test/java/io/github/liquibaseui/app/service/ChangesetDeletionServiceTest.java`  | Eligibility matrix, pending-everywhere rule, unreadable env, restore on failure, audit calls.                                                                                     |
| `liquibase-ui-app/src/test/java/io/github/liquibaseui/app/service/MasterChangelogLocksTest.java`      | Same path → same lock, different masters → independent.                                                                                                                           |

### Files to be modified

| File                                                                                                                                                                                                                                                                                                                                                                           | Reason                                                                                                                                                                            |
|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `liquibase-ui-core/.../error/ErrorCode.java`                                                                                                                                                                                                                                                                                                                                   | Add `TAG_EXISTS`, `CHANGESET_NOT_PENDING`, `CHANGESET_NOT_DELETABLE` under a `// v12` comment.                                                                                    |
| `liquibase-ui-core/.../domain/operation/OperationPlan.java`                                                                                                                                                                                                                                                                                                                    | Nullable `promotionTag` (DDL_PROMOTION only); delegating constructors keep the old call sites compiling (A12).                                                                    |
| `liquibase-ui-core/.../domain/operation/OperationFingerprint.java`                                                                                                                                                                                                                                                                                                             | `fromCore` overload with the tag (A12).                                                                                                                                           |
| `liquibase-ui-core/.../service/OperationPlanner.java`                                                                                                                                                                                                                                                                                                                          | `planPromotion(connectionId, eligibleCount, overrideReason, tag)`; tag rule (A11); the 3-arg overload delegates with `null`.                                                      |
| `liquibase-ui-core/.../port/DatabaseStateReader.java`                                                                                                                                                                                                                                                                                                                          | `HistoryEntry` gets a nullable `tag` plus a 5-arg compat constructor (A16).                                                                                                       |
| `liquibase-ui-core/.../service/StatusService.java`                                                                                                                                                                                                                                                                                                                             | `tags(connectionId)` (A16).                                                                                                                                                       |
| `liquibase-ui-core/.../service/AuditService.java`                                                                                                                                                                                                                                                                                                                              | `recordChangesetDeletion(...)` builds and appends one `AuditEvent` per connection (A10). Needs `ClockPort`; its config bean is updated.                                           |
| `liquibase-ui-engine/.../liquibase/execution/UpdateSqlMigrationEngine.java`                                                                                                                                                                                                                                                                                                    | Use `plan.promotionTag()` when set; `TagChecker` pre-check before the update; tag in the result message (A13, A14).                                                               |
| `liquibase-ui-engine/.../liquibase/execution/LiquibaseUpdateExecutor.java`                                                                                                                                                                                                                                                                                                     | Implements `TagChecker` with `TagExistsCommandStep` on `DATABASECHANGELOG`.                                                                                                       |
| `liquibase-ui-engine/.../liquibase/preview/LiquibasePreviewSqlGenerator.java`                                                                                                                                                                                                                                                                                                  | `DDL_PROMOTION` with a tag: tag-exists check, then the trailing comment line (A13).                                                                                               |
| `liquibase-ui-engine/.../liquibase/status/LiquibaseStatusSuppliers.java`                                                                                                                                                                                                                                                                                                       | Map `ran.getTag()` into `HistoryEntry` (A16).                                                                                                                                     |
| `liquibase-ui-app/.../config/CoreServiceConfiguration.java`                                                                                                                                                                                                                                                                                                                    | Pass the `TagChecker` to `UpdateSqlMigrationEngine`; pass `ClockPort` to `AuditService` if its constructor changes.                                                               |
| `liquibase-ui-app/.../service/ChangesetAuthoringService.java`                                                                                                                                                                                                                                                                                                                  | Use `MasterChangelogLocks` instead of its own lock map (no behaviour change).                                                                                                     |
| `liquibase-ui-app/.../service/MasterChangelogEditor.java`                                                                                                                                                                                                                                                                                                                      | Add `withoutInclude` to the interface, the XML and the YAML implementations (A5).                                                                                                 |
| `liquibase-ui-app/.../view/authoring/AuthoringView.java`                                                                                                                                                                                                                                                                                                                       | On success: notification, then navigate to Overview (DDL) or Changelogs (DML) (D3, A1).                                                                                           |
| `liquibase-ui-app/.../view/changelogs/ChangelogsView.java`                                                                                                                                                                                                                                                                                                                     | Injects `ChangesetDeletionService`; second background load; reload after delete; Javadoc no longer says read-only.                                                                |
| `liquibase-ui-app/.../view/changelogs/ChangelogCard.java`                                                                                                                                                                                                                                                                                                                      | Row Delete button (eligible rows only), tooltip on ineligible pending rows, "delete unavailable" banner.                                                                          |
| `liquibase-ui-app/.../view/promote/PromoteView.java`                                                                                                                                                                                                                                                                                                                           | Optional Tag `TextField id=promote-tag` above the panel; validation; planner gets the tag; hidden for MongoDB targets.                                                            |
| `liquibase-ui-app/.../view/rollback/RollbackTargetInput.java`                                                                                                                                                                                                                                                                                                                  | Tag `TextField` → `ComboBox<String>` with custom values; `setTagSuggestions(List<String>)` (A17).                                                                                 |
| `liquibase-ui-app/.../view/rollback/RollbackView.java`                                                                                                                                                                                                                                                                                                                         | Loads `statusService.tags(connectionId)` on target change, cancelling the previous load, and passes the result to the input.                                                      |
| `liquibase-ui-app/src/main/resources/i18n/messages_en.properties`                                                                                                                                                                                                                                                                                                              | `authoring.result.notification`, `changelogs.delete*`, `promote.tag*`, `rollback.tag.helper`, `error.TAG_EXISTS`, `error.CHANGESET_NOT_PENDING`, `error.CHANGESET_NOT_DELETABLE`. |
| `liquibase-ui-app/src/main/resources/META-INF/resources/styles/` (the changelogs stylesheet)                                                                                                                                                                                                                                                                                   | Only if the row action needs layout. Tokens only.                                                                                                                                 |
| Tests: `OperationPlanTest`, the planner test, `StatusService` test, `AuditService` test, `UpdateSqlMigrationEngineTest`, `UpdateSqlMigrationEngineContainersTest`, `LiquibaseDatabaseStateReaderTest`, `ChangesetAuthoringServiceTest`, `MasterChangelogEditorTest`, `AuthoringViewTest`, `ChangelogsViewTest`, `PromoteViewTest`, the Rollback view test (created if missing) | Cover the new behaviour.                                                                                                                                                          |

### Files that must NOT be touched

- `liquibase-ui-dist/**`, `liquibase-ui-cli/**`.
- `liquibase-ui-store/**`: the audit table already has every field used here.
- Any `docs/v1`–`docs/v11` file (cross-links only, if at all).
- `MetadataStep`, `TargetPaths`, `ChangesetIdGenerator`, `IdPreviewLoader`: the SQL format was
  dropped.
- `RollbackService` / `LiquibaseRollbackAdapter`: rollback by tag already works.
- No direct SQL against tracking tables: tags are written and checked through Liquibase commands
  and read through `DatabaseStateReader`.
- The legacy JavaFX code, `.vaadin/vaadin-dev*`, the `vaadin-devloop` skill folders.

### New dependencies

None. `TagExistsCommandStep` and `RanChangeSet#getTag` ship in `liquibase-core` 4.x.

## Implementation steps

- [x] Task 1: Core: error codes, promotion tag on the plan and fingerprint
    - What: add `TAG_EXISTS`, `CHANGESET_NOT_PENDING` and `CHANGESET_NOT_DELETABLE` and their
      `error.<CODE>` i18n keys. Add the nullable `promotionTag` to `OperationPlan` (DDL_PROMOTION
      only) and include it in the fingerprint. Add `OperationPlanner.planPromotion(..., tag)` with
      the A11 rule.
    - Files: `ErrorCode.java`, `OperationPlan.java`, `OperationFingerprint.java`,
      `OperationPlanner.java`, `messages_en.properties`, `OperationPlanTest.java`, the planner test.
    - Verify: `./mvnw -pl liquibase-ui-core test`. Tests cover: a tag on a non-promotion plan is
      rejected; a different tag gives a different fingerprint; a null tag keeps today's fingerprint;
      an invalid tag gives `VALIDATION_FAILED`. Then `./mvnw -pl liquibase-ui-app -am -DskipTests
      compile`.

- [x] Task 2: Engine: write the user's tag, refuse an existing one
    - What: add `TagChecker` to `UpdateSqlMigrationEngine` and implement it in
      `LiquibaseUpdateExecutor`. Preview checks the tag and appends the comment line. Execute checks
      again before the update, writes `promotionTag` or the automatic tag, and puts the tag in the
      result message. Wire it in `CoreServiceConfiguration`.
    - Files: `UpdateSqlMigrationEngine.java`, `LiquibaseUpdateExecutor.java`,
      `LiquibasePreviewSqlGenerator.java`, `CoreServiceConfiguration.java`,
      `UpdateSqlMigrationEngineTest.java`, `UpdateSqlMigrationEngineContainersTest.java`.
    - Verify: `./mvnw -pl liquibase-ui-engine test` (Docker on). The fakes check that an existing
      tag gives `TAG_EXISTS` and the update executor is never called, and that with no tag the
      automatic tag is written. The containers test promotes with `release-1`, then checks that
      `tag-exists` is true and that rollback by `release-1` succeeds.

- [x] Task 3: Promote DDL: optional Tag field
    - What: add `TextField id=promote-tag` above the panel, with a helper explaining the automatic
      tag. A value change validates it and re-sets the planner with the tag. An invalid tag disables
      Preview. The field is hidden for MongoDB targets. Add i18n keys `promote.tag*`.
      `ConfirmedPlans.of` must copy `promotionTag`, or the confirmed plan loses the user's tag
      (found
      in Task 1).
    - Files: `PromoteView.java`, `messages_en.properties`, `PromoteViewTest.java`,
      `app/ui/ConfirmedPlans.java`, `ConfirmedPlansTest.java` (new if missing),
      `view/promote/PromotionTagField.java` (new), `OperationPlan.java`, `OperationPlanner.java`,
      `OperationPlannerTest.java` (the tag rule moves to `OperationPlan`, so the view can use it
      without calling the engine-backed planner).
    - Verify: `./mvnw -pl liquibase-ui-app -am test -Dtest='PromoteViewTest'`. The tests cover: an
      empty tag gives a null tag on the plan; `rel 1` makes the field invalid and disables Preview;
      `release-1` reaches the planner; editing after a preview clears it. Then `vaadin-dev apply`
      exits 0.

- [x] Task 4: Core and engine: read existing tags
    - What: add the nullable `HistoryEntry.tag` and its compat constructor, map it in
      `LiquibaseStatusSuppliers`, and add `StatusService.tags(connectionId)` (A16).
    - Files: `DatabaseStateReader.java`, `LiquibaseStatusSuppliers.java`, `StatusService.java`, the
      `StatusService` test, `LiquibaseDatabaseStateReaderTest.java`,
      `UpdateSqlMigrationEngineContainersTest.java` (assert the promoted tag shows in `tags`).
    - Verify: `./mvnw -pl liquibase-ui-core,liquibase-ui-engine test`. Tests cover: tags are
      distinct, newest first, and blank or null tags are skipped. Then `./mvnw -pl liquibase-ui-app
      -am -DskipTests compile`, so `OverviewViewTest` and the other `HistoryEntry` users still
      compile.

- [x] Task 5: Rollback: tag combo box
    - What: in `RollbackTargetInput`, replace the tag `TextField` with a `ComboBox<String>` (same
      id,
      custom values allowed, helper `rollback.tag.helper`) and add `setTagSuggestions`.
      `RollbackView` loads the tags on target change through `BackgroundTasks`, cancelling the older
      load. A load failure gives an empty list and a WARN log (A17).
    - Files: `RollbackTargetInput.java`, `RollbackView.java`, `messages_en.properties`, the Rollback
      view test.
    - Verify: `./mvnw -pl liquibase-ui-app -am test -Dtest='Rollback*'`. The tests cover:
        - the suggestions equal the stubbed `tags()` result in order;
        - picking one gives `RollbackTarget.byTag(tag)`;
        - a typed custom value works;
        - switching the target reloads the suggestions;
        - a failing load leaves an empty list and typing still works.
          Then `vaadin-dev apply` exits 0.

- [x] Task 6: Authoring: redirect after Generate
    - What: on success, open the notification, then navigate to `OverviewView` (DDL) or
      `ChangelogsView` (DML). The failure path is unchanged. Add the i18n key
      `authoring.result.notification`, and remove `authoring.result.valid*` if nothing uses it any
      more.
    - Files: `AuthoringView.java`, `messages_en.properties`, `AuthoringViewTest.java`,
      `view/authoring/AuthoringResult.java` (new; keeps the view under the 250-line limit),
      `view/authoring/MetadataStep.java` (only to drop the now unused `clearForNext`).
    - Verify: `./mvnw -pl liquibase-ui-app -am test -Dtest='AuthoringViewTest'`. The tests cover:
      DDL
      success lands on `OverviewView` with a notification containing the id; DML success lands on
      `ChangelogsView`; an invalid changeset stays on `AuthoringView` with the error badge. Then
      `vaadin-dev apply` exits 0.

- [x] Task 7: Master editor: remove an include
    - What: add `withoutInclude` to `MasterChangelogEditor`, `Xml` and `Yaml` (A5). It is pure text
      and keeps the line separators.
    - Files: `MasterChangelogEditor.java`, `MasterChangelogEditorTest.java`,
      `ChangesetAuthoringServiceTest.java` (only its two lambda editor stubs).
    - Verify: `./mvnw -pl liquibase-ui-app -am test -Dtest='MasterChangelogEditorTest'`. The tests
      cover:
        - XML: an include on its own line, an include inline with other content, CRLF, an include
          inside a comment (ignored), zero or two matches gives `CHANGELOG_MASTER_UNSUPPORTED`;
        - YAML: 2- and 4-space lists, the last item reverts to `[]`, comments kept, and
          `withInclude`
          followed by `withoutInclude` returns the original text.

- [x] Task 8: Shared master lock and the delete audit
    - What: add `MasterChangelogLocks` and switch `ChangesetAuthoringService` to it. Add
      `AuditService.recordChangesetDeletion(...)` (A10) and update the `AuditService` bean in
      `CoreServiceConfiguration` if its constructor changes.
    - Files: `MasterChangelogLocks.java` (new), `MasterChangelogLocksTest.java` (new),
      `ChangesetAuthoringService.java`, `ChangesetAuthoringServiceTest.java` (constructor only),
      `AuditService.java`, the `AuditService` test, `CoreServiceConfiguration.java`.
    - Verify: `./mvnw -pl liquibase-ui-app -am test
      -Dtest='MasterChangelogLocksTest,ChangesetAuthoringServiceTest,AuditService*'`. The tests
      cover: one event per connection with a shared operation id; the success and failure shapes;
      all v11 authoring tests still green.

- [x] Task 9: Deletion service
    - What: add `ChangesetDeletionService` with `deletability(...)` and `delete(...)` (A2–A10).
      Statuses are read in parallel per environment, the same pattern as `OverviewLoader`, with a
      bounded executor that propagates the security context. `delete` takes the master lock, then
      the connection locks in UUID order, re-checks, edits the master, validates, deletes the file,
      restores on failure, and audits.
    - Files: `ChangesetDeletionService.java` (new), `ChangesetDeletionServiceTest.java` (new).
    - Verify: `./mvnw -pl liquibase-ui-app -am test -Dtest='ChangesetDeletionServiceTest'`, using
      fakes and a temp project. The tests cover:
        - pending everywhere: the file is gone, the include is gone, the master parses, and there is
          one success audit per connection;
        - deployed in one env gives `CHANGESET_NOT_PENDING`, no change, and a failure audit;
        - an unreadable env blocks with that env's code;
        - an env with no connection is ignored (D5);
        - an inline changeset, a two-changeset file or a missing include gives
          `CHANGESET_NOT_DELETABLE`;
        - when the file delete fails, the master is restored byte for byte;
        - a DML changeset is checked against `DATABASECHANGELOG_DML`;
        - an audit write failure after the delete keeps the delete and reports `AUDIT_UNAVAILABLE`.

- [x] Task 10: Changelogs view: Delete action
    - What: add `DeletabilityLoader`, which runs after the file load. `ChangelogCard` shows a
      trailing Delete button (`id=changelog-<kind>-delete-<changesetId>`, tertiary, error variant,
      trash icon, `aria-label`) only on eligible rows, a tooltip on ineligible pending rows, and a
      banner when an environment could not be read. The `DeleteChangesetDialog` confirm runs the
      delete in `BackgroundTasks`, then shows a success notification and reloads, or an error
      notification with `error.<CODE>`. Add i18n keys `changelogs.delete*`. Update the Javadoc.
    - Files: `DeletabilityLoader.java` (new), `DeleteChangesetDialog.java` (new),
      `ChangelogsView.java`, `ChangelogCard.java`, `messages_en.properties`, the stylesheet (only if
      needed), `ChangelogsViewTest.java`, plus `ChangesetDeletionService.java` and
      `ChangesetDeletionServiceTest.java` (parser NPE fix). The audit warning uses
      `changelogs.delete.auditUnavailable`, because `error.AUDIT_UNAVAILABLE` says the operation was
      not started.
    - Verify: `./mvnw -pl liquibase-ui-app -am test -Dtest='Changelog*'`. The tests cover:
        - no button while statuses are still loading;
        - a button only on an eligible row;
        - confirm removes the row after the reload;
        - cancel changes nothing;
        - an unreadable env shows the banner and no buttons;
        - an OPERATOR session sees the button (D7).
          Then `vaadin-dev apply` exits 0.

- [x] Task 11: Full build and spec cross-link
    - What: run the whole build. If `docs/README.md` indexes milestone directories, add a v12 line.
    - Files: `docs/README.md` (only if it has a version index), `docs/v12/PLAN.md` (checkboxes).
    - Verify: `./mvnw clean package` is green. Then `java -jar …` plus
      `curl -sI http://127.0.0.1:8080/login` returns 200. The pages are not viewed in a browser
      unless asked.

## Edge cases and risks

| Risk / edge case                                                          | Handling                                                                                                                                                       |
|---------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Notification lost on navigation                                           | Opened on the `UI` before `navigate`. Covered in Task 6.                                                                                                       |
| A promotion applies the changeset between the status check and the delete | The delete holds every checked connection's `ConnectionOperationLock` and re-checks inside it (A8).                                                            |
| Another user authors into the same master during a delete                 | The shared `MasterChangelogLocks` serializes them (A7).                                                                                                        |
| Changeset ran on a database the app has no connection to                  | It cannot be detected (D5). The confirm dialog says "pending in every environment configured in liquibase-ui".                                                 |
| Master changed by hand into a shape the editor does not recognise         | `CHANGELOG_MASTER_UNSUPPORTED`; nothing is written. The eligibility check finds this early, so no button is shown.                                             |
| File removal fails after the master edit                                  | Master restored from the saved bytes; error notification; failure audited.                                                                                     |
| Audit write fails after a successful delete                               | The delete stands; ERROR log; warning notification (A10). Accepted, because the file change cannot be made atomic with the audit store.                        |
| Changelogs page gets slower (it now reads databases)                      | The file list renders first; deletability loads in a second background task in parallel per environment. Unreadable envs do not block the file view.           |
| Tag already exists on the target                                          | `TAG_EXISTS` at preview and again before the update, so the update never runs.                                                                                 |
| Tag changed after preview                                                 | The planner is re-set and the fingerprint covers the tag, so the old plan cannot execute.                                                                      |
| Tag write fails after a successful update                                 | The update stays applied (two Liquibase commands, no shared transaction). The error is surfaced. Same as today's automatic tag.                                |
| Long histories make the tag list slow or large                            | Read in the background, off the UI thread. `ComboBox` filters on the client. Acceptable for a single-server tool; revisit if histories reach very large sizes. |
| `HistoryEntry` gains a component                                          | The compat constructor keeps the 5 existing call sites compiling; Task 4 verifies with an app compile.                                                         |

## Test plan

- [x] AC1: After a successful Generate of a DDL changeset, the user is on Overview and sees a
  success notification with the changeset id.
    - Tested in: Task 6
    - How: `AuthoringViewTest`: the route is `OverviewView` and a `Notification` containing the id
      is open.
- [x] AC2: After a successful Generate of a DML changeset, the user is on Changelogs with the same
  notification.
    - Tested in: Task 6
    - How: `AuthoringViewTest` with the DML stream: the route is `ChangelogsView`.
- [x] AC3: After a failed Generate, the user stays on Authoring with the error badge.
    - Tested in: Task 6
    - How: `AuthoringViewTest` with an invalid changelog.
- [x] AC4: The Changelogs page shows a Delete action only for changesets pending in every
  environment that has a connection, in their own file included directly by the master.
    - Tested in: Task 9, Task 10
    - How: the service eligibility matrix and the view's button presence per row.
- [x] AC5: Deleting removes the include from the master and the file from disk; the master still
  validates and no longer lists the changeset.
    - Tested in: Task 7, Task 9
    - How: editor round-trip tests and the service happy path on a temp project.
- [x] AC6: A changeset applied in any environment cannot be deleted, even when the page was loaded
  before it was applied.
    - Tested in: Task 9
    - How: the fake status returns PENDING for `deletability`, then DEPLOYED for `delete`, so the
      result is `CHANGESET_NOT_PENDING` and the files are unchanged.
- [x] AC7: When an environment cannot be read, delete is unavailable for that stream and the page
  says which environment.
    - Tested in: Task 9, Task 10
    - How: the fake throws `HOST_UNREACHABLE` for one env; the view shows the banner and no buttons.
- [x] AC8: Environments with no connection for the logical database do not block delete.
    - Tested in: Task 9
    - How: a project with an extra environment with no connection still allows the delete.
- [x] AC9: A failed delete leaves the master byte-identical and the file in place.
    - Tested in: Task 9
    - How: the file delete fails through an injected fake; master bytes are compared.
- [x] AC10: Delete asks for confirmation; cancel changes nothing.
    - Tested in: Task 10
    - How: `ChangelogsViewTest` drives the `ConfirmDialog` cancel and confirm.
- [x] AC11: Every confirmed delete attempt is audited once per connection of the logical database,
  with user, changeset and outcome; it appears on the Audit page.
    - Tested in: Task 8, Task 9
    - How: the `AuditService` test checks the event shape; the deletion service test checks the
      success and failure events and the count per connection.
- [x] AC12: The Promote DDL page has an optional Tag field; an empty tag keeps the automatic
  `liquibase-ui/...` tag.
    - Tested in: Task 1, Task 2, Task 3
    - How: the plan's `promotionTag == null`; the engine unit test asserts the automatic tag.
- [x] AC13: A valid tag is written to `DATABASECHANGELOG` after the promotion, appears in the
  preview and the audit message, and Rollback by that tag works.
    - Tested in: Task 2, Task 3
    - How: the containers test promotes with `release-1`, checks `tag-exists` and the message, and
      runs a rollback by `release-1`. The view test confirms the planner receives the tag.
- [x] AC14: A tag that already exists on the target, or an invalid tag, is refused before any
  changeset runs.
    - Tested in: Task 1, Task 2, Task 3
    - How: the planner refuses an invalid tag; the engine throws `TAG_EXISTS` at preview and before
      the update, and the update executor is never called; the view disables Preview.
- [x] AC15: Changing the tag after preview invalidates the previewed plan.
    - Tested in: Task 1, Task 3
    - How: the fingerprint differs per tag; the view test checks that the panel's plan is cleared.
- [x] AC16: On Rollback, "By tag" suggests the target connection's existing tags, newest first, and
  still accepts a typed tag.
    - Tested in: Task 4, Task 5
    - How: the `StatusService.tags` ordering test; the view tests for the suggestions, a pick, a
      custom value and a target switch.
- [x] AC17: If tags cannot be read, Rollback still works with a typed tag.
    - Tested in: Task 5
    - How: a failing `tags()` stub leaves an empty list and a typed value gives a `RollbackTarget`.

## Open questions

None blocking. The answers from 2026-12-17 are recorded as D2, D3, D5, D8 and D11.

Two details to confirm or change while building:

1. A10: if the audit write fails *after* a successful delete, the plan keeps the delete and warns
   the user. The alternative is to check that the audit store is writable before deleting, and
   refuse the delete when it is not.
2. A16: the tag suggestions include the automatic `liquibase-ui/...` promotion tags. The
   alternative is to hide them and show only tags that users named.
