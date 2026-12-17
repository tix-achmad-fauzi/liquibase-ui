# PLAN — liquibase-ui v11 / Changeset authoring: DDL/DML target, rollback SQL, auto-include

| Field          | Value                                                                      |
|----------------|----------------------------------------------------------------------------|
| **Version**    | docs/v11: authoring writes into the DDL or DML stream and wires the master |
| **Builds on**  | [docs/v10](../v10/) (scaffold layout), [docs/v7](../v7/) (Vaadin server)   |
| **Status**     | Approved 2026-12-16 (decisions D1–D9 below)                                |
| **PRD / TECH** | None on purpose (D1). This PLAN is the spec for v11                        |

## Context

The Authoring screen (`AuthoringView` + `MetadataStep`) asks for a full output path relative to the
project root (default `db/generated/new-changeset.xml`), takes only forward SQL, and leaves the user
to include the new file in a master changelog by hand (`authoring.result.validText` says so).
v10 projects now have a fixed layout (`ddl|dml/db.changelog-master.<ext>` + `changesets/`), so the
screen can pick the folder itself, take rollback SQL, generate the changeset id, and add the include
for the user.

## Skills (load before building each task)

- Always: `.claude/skills/spring-boot/SKILL.md` (ignore REST/JPA/OpenAPI),
  `.claude/skills/design-patterns/SKILL.md` (Strategy for the per-format master editor).
- UI tasks (6, 7): `views-and-navigation`, `reusable-components`, `vaadin-layouts`,
  `forms-and-validation`, `i18n-localization`, `vaadin-aura-design-system`, `ui-unit-testing`.
- Test tasks: `jacoco/SKILL.md`.

## Decisions (2026-12-16)

| #  | Question                  | Decision                                                                                                                                                             |
|----|---------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| D1 | Write a PRD/TECH for v11? | No. This PLAN is the spec; AC1–AC14 below are the acceptance criteria.                                                                                               |
| D2 | Where does the file go?   | `<folder of the selected logical database's DDL or DML master>/changesets/<file>`; `changesets/` is created when missing.                                            |
| D3 | Rollback SQL required?    | **Optional.** Empty → the changeset has no rollback block.                                                                                                           |
| D4 | File name field           | Bare file name only. Extension appended from the format; a typed matching extension is accepted. No `/`, `\`, leading dot.                                           |
| D5 | Which logical database?   | The one selected in the app's top bar (`ProjectSession.selectedLogicalDatabase()`). No selector in step 1.                                                           |
| D6 | Changeset id              | **Generated, read-only**: `<YYYYMMDDHH>-<sequence>-<title>`. Hour from the **server's time zone**. Regenerated on Generate. A duplicate id in the stream is refused. |
| D7 | `<title>`                 | New required **Title** field in step 1, slugified (`Add orders table` → `add-orders-table`). Comment stays a separate field.                                         |
| D8 | `<sequence>`              | **Per stream, global**: highest sequence already used in that stream + 1, 4 digits zero-padded (`0001`, …), never resets.                                            |
| D9 | File name prefill         | Prefilled with the changeset id (+ extension), kept in sync while the user has not edited it; the user may still change it.                                          |

---

## Summary

Step 1 of the authoring wizard gets a required **Stream** `Select` (`DDL` / `DML`, default DDL), a
required **Title** field, and the **Output file** field becomes a bare **File name**. The changeset
id is no longer typed: it is generated as `<YYYYMMDDHH>-<sequence>-<title>`, e.g.
`2026121614-0003-add-orders-table`, and shown read-only. The file name is prefilled with the same
value (`2026121614-0003-add-orders-table.yaml`). The target folder is derived from the logical
database selected in the top bar: DDL → parent of `changelogs.ddl` + `changesets/`, DML → parent of
`changelogs.dml` + `changesets/`. Step 2 gets a second, optional text area **Rollback SQL** below
the migrate SQL. On **Generate changeset** the service, under a per-master lock, recomputes the id,
refuses a duplicate, writes the changeset file (with a `<rollback>` / `rollback:` block when given),
appends an include of it to that stream's master changelog (`db.changelog-master.yaml|xml`; the
request's "db.changelogmaster.yaml" is read as this file), and validates the **master** with
Liquibase. If anything fails, the new file is deleted and the master is restored byte-for-byte.

No conflict with earlier specs was found. Divergences to note: the v7 text (FR-18) described
authoring as "write a file, include it yourself" with a user-typed changeset id; v11 changes both on
purpose.

## Assumptions

1. **Which logical database (D5).** The one selected in the top bar. No project open or no logical
   database selected → step 1 shows a message and Next is disabled.
2. **No DML root.** `ChangelogRoots.dmlRoot` is optional. If the selected logical database has none,
   the `DML` item is disabled in the Select with a helper text.
3. **File name rule.** `^[A-Za-z0-9][A-Za-z0-9._-]{0,149}$` after trimming. If it already ends with
   an extension of the chosen format (`.xml`, `.yaml`, `.yml`) it is kept; otherwise
   `format.extension()` is appended.
4. **Title slug (D7).** Lowercase, every run of characters outside `[a-z0-9]` becomes one `-`,
   leading/trailing `-` removed, cut to 50 characters. Accents are stripped first (`Normalizer`
   NFD). A title whose slug is empty (e.g. only symbols) is invalid.
5. **Changeset id (D6, D8).**
    - `YYYYMMDDHH` from the existing `Clock` bean (UTC) re-zoned with `ZoneId.systemDefault()`
      inside the generator; the bean itself is not changed.
    - `<sequence>`: parse every changeset id in the stream (listed from the stream's master with
      `LiquibaseChangelogInspector`) **and** every file name in `<master dir>/changesets/` against
      `^\d{10}-(\d{4,})-`; next = max + 1, formatted `%04d` (grows past 4 digits after 9999). No
      match → `0001`. Ids that don't follow the pattern (older changesets) are ignored.
    - The id shown in step 1 is a preview. On Generate the id is computed again **inside the master
      lock**, so two users get different sequences. If the hour or sequence changed since the
      preview, the final id is used; the file name follows it only if the user had not edited the
      file name (the result message shows the final id and file).
    - **Duplicate check:** if any changeset in the stream already has the final id (any author, any
      file), Generate is refused with `CHANGESET_ID_EXISTS`. With the lock and sequence this should
      only happen for hand-written changesets.
6. **Master formats supported for wiring:** YAML (`.yaml`/`.yml`) and XML. A `.sql` or `.json`
   master → refused with a typed error before anything is written. The changeset file's format
   (XML/YAML, `AuthoringFormat`) is independent of the master's; Liquibase accepts mixed includes.
7. **Include form.** `file: changesets/<name>` with `relativeToChangelogFile: true` (same as the v10
   scaffold), appended as the **last** entry so the new changeset runs after existing ones.
8. **Master editing is textual, not a re-serialisation,** so comments and formatting survive:
    - XML: insert `    <include file="changesets/<name>" relativeToChangelogFile="true"/>` before
      the last `</databaseChangeLog>`.
    - YAML: if the root is the empty flow list `databaseChangeLog: []`, replace that line with
      `databaseChangeLog:` + the include item; otherwise append the include item at the end of the
      file using the indentation of the existing top-level list items (default 2 spaces). A master
      whose shape is not recognised (e.g. `databaseChangeLog` not the last top-level key) is refused
      with a typed error rather than guessed.
    - The result is always checked by parsing the master with `LiquibaseChangelogInspector`
      (the new changeset must be among the parsed changesets); otherwise everything is rolled back.
9. **Duplicate include.** Cannot happen for a new file name (the file must not exist).
10. **Rollback rendering.** XML: `<rollback><![CDATA[...]]></rollback>` (same `]]>` splitting as
    the forward SQL). YAML: `rollback:` → `- sql:` → `sql: |` block, indented like the forward SQL.
11. **Concurrency.** id computation, duplicate check, file create, master edit and validation run
    as one critical section under an in-JVM lock keyed by the master's real path. The changeset
    file is still created atomically with `Files.createFile`.
12. **Roles.** Authoring stays `@PermitAll` (FR-V7-03): it changes project files, never a database.
13. **Errors.** New `ErrorCode` values: `CHANGELOG_MASTER_UNSUPPORTED` (master format or shape not
    editable), `CHANGELOG_STREAM_UNAVAILABLE` (no DML root / no logical database) and
    `CHANGESET_ID_EXISTS`. Existing `CHANGELOG_INVALID`, `PATH_OUTSIDE_ROOT`, `VALIDATION_FAILED`
    are reused. Views show `error.<CODE>` i18n messages.

## Impact analysis

### Files to be created

| File                                                                                              | Purpose                                                                                                                                                                   |
|---------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/service/ChangelogStream.java`           | Enum `DDL`, `DML`; resolves the master path from a `LogicalDatabase`'s `ChangelogRoots`.                                                                                  |
| `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/service/MasterChangelogEditor.java`     | Strategy: `String withInclude(String masterText, String relativeFile)`; factory by master extension (YAML/XML), throws `CHANGELOG_MASTER_UNSUPPORTED`. Pure text, no I/O. |
| `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/service/ChangesetIdGenerator.java`      | Pure logic: `slug(title)`, `nextSequence(existingIds, existingFileNames)`, `id(Instant, sequence, slug)` in the server zone. No I/O.                                      |
| `liquibase-ui-app/src/test/java/io/github/liquibaseui/app/service/MasterChangelogEditorTest.java` | Empty YAML list, populated YAML list (2- and 4-space indents), v10 scaffold masters with comments, XML with/without includes, unsupported shapes and `.sql`/`.json`.      |
| `liquibase-ui-app/src/test/java/io/github/liquibaseui/app/service/ChangesetIdGeneratorTest.java`  | Slug rules, sequence from ids and file names, ignoring non-matching ids, padding past 9999, hour formatting with a fixed clock and zone.                                  |

(Kept in `app.service` next to `ChangesetAuthoringService`, where authoring already lives; no new
core port, because authoring is file-only and already uses the engine inspector directly.)

### Files to be modified

| File                                                                            | Reason                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       |
|---------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `liquibase-ui-app/.../service/ChangesetAuthoringService.java`                   | `AuthoringRequest` takes `LogicalDatabase` + `ChangelogStream` + `title` + optional `fileName` (null = follow the id) + optional `rollbackSql`, no `changesetId` / `outputPath`; new `previewId(...)`; resolves `<master dir>/changesets/<file>`; renders rollback; under the lock: compute id, duplicate check, write file, edit master, validate, restore on failure. Gets the `Clock` bean through its constructor. `checkOutput` takes the new inputs; new `OutputStatus.INVALID_NAME`. Result record returns final id, file and master. |
| `liquibase-ui-app/.../view/authoring/MetadataStep.java`                         | Stream `Select<ChangelogStream>`; Title field; changeset id read-only preview; File name replacing the path field, prefilled and synced from the id until edited; DML disabled without a DML root; `Metadata` record carries stream, title, file name (or null when synced).                                                                                                                                                                                                                                                                 |
| `liquibase-ui-app/.../view/authoring/AuthoringView.java`                        | Second `TextArea id=authoring-rollback-sql` (optional) in step 2; passes the selected logical database; refreshes the id preview; target text shows the resolved file and master; result text shows the final id and says the master was updated.                                                                                                                                                                                                                                                                                            |
| `liquibase-ui-core/.../error/ErrorCode.java`                                    | Add `CHANGELOG_MASTER_UNSUPPORTED`, `CHANGELOG_STREAM_UNAVAILABLE`, `CHANGESET_ID_EXISTS`.                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| `liquibase-ui-app/src/main/resources/i18n/messages_en.properties`               | `authoring.stream*`, `authoring.title*`, `authoring.changesetId.helper`, `authoring.fileName*`, `authoring.rollbackSql*`, `authoring.noLogicalDatabase`, updated `authoring.target` / `authoring.result.*Text`, `error.CHANGELOG_MASTER_UNSUPPORTED`, `error.CHANGELOG_STREAM_UNAVAILABLE`, `error.CHANGESET_ID_EXISTS`; remove the obsolete `authoring.output.*` keys.                                                                                                                                                                      |
| `liquibase-ui-app/src/test/java/.../service/ChangesetAuthoringServiceTest.java` | New request shape, id generation, duplicate refusal, rollback rendering, master wiring and restore-on-failure.                                                                                                                                                                                                                                                                                                                                                                                                                               |
| `liquibase-ui-app/src/test/java/.../view/authoring/AuthoringViewTest.java`      | New fields, read-only id, prefill sync, DML disabled, end-to-end write + include.                                                                                                                                                                                                                                                                                                                                                                                                                                                            |

### Files that must NOT be touched

- `liquibase-ui-engine` (the existing `LiquibaseChangelogInspector` is reused as is), `-store`,
  `-cli`, `-dist`.
- `CoreServiceConfiguration`'s `Clock` bean (stays UTC; the generator re-zones its own copy).
- `ProjectScaffold`, `ChangelogFormat`, the v10 scaffold templates and the first-launch flow.
- `ProjectSession`, `ChangelogRoots`, `LogicalDatabase` (read only).
- Other `docs/vN` trees and legacy JavaFX code.

### New dependencies

None.

---

## Implementation steps

- [x] Task 1: Spike — Liquibase accepts the edited masters
    - What: In a scratch test, take the v10 YAML and XML scaffold masters, apply the planned text
      edits by hand (include a YAML and an XML changeset, with and without a rollback block), and
      run `LiquibaseChangelogInspector.validate` + changeset listing on the master. Confirm mixed
      include (XML master → YAML changeset and vice versa), that a YAML rollback block with
      `sql: |` parses, and that the inspector's listing exposes the ids needed for the sequence and
      duplicate check. Write the outcome as a note at the end of this PLAN.
    - Files: scratch test only (not committed), PLAN.md note.
    - Verify: all cases parse and list the new changeset with the right id/author.

- [x] Task 2: Master changelog editor
    - What: `MasterChangelogEditor` strategy (YAML, XML) and factory per Assumption 8; three new
      `ErrorCode` values.
    - Files: `MasterChangelogEditor.java`, `MasterChangelogEditorTest.java`, `ErrorCode.java`,
      `messages_en.properties` (the three `error.*` keys only; added here because
      `MessagesI18nProviderTest` requires a message for every `ErrorCode`; decided 2026-12-16).
    - Verify:
      `./mvnw -pl liquibase-ui-app -am test -Dtest=MasterChangelogEditorTest -Dsurefire.failIfNoSpecifiedTests=false`;
      outputs match expected text, comments preserved, unsupported inputs throw
      `CHANGELOG_MASTER_UNSUPPORTED`.

- [x] Task 3: Stream resolution and rollback rendering
    - What: `ChangelogStream` enum; `AuthoringRequest` reshaped (logical database, stream, title,
      optional file name, optional rollback); file-name rule and extension handling (Assumption 3);
      target path `<master dir>/changesets/<file>` confined with
      `WorkspaceFolderPicker.requireInside`; rollback block in `asXml` / `asYaml`. Id still passed
      in by the test at this point; no master editing yet.
    - Decision (2026-12-16): additive API. Reshaping `AuthoringRequest` / `checkOutput` would have
      broken `AuthoringView` / `MetadataStep` (not in this task's files) and with them the build.
      The
      new shape is `StreamAuthoringRequest` + `checkOutput(root, logicalDatabase, stream, fileName,
      format)` + `generateAndValidate(request, changesetId)`; the legacy `AuthoringRequest`, the old
      `checkOutput` and `OutputStatus.WRONG_EXTENSION` stay until Task 7 switches the view over.
      Task 5
      replaces the two-argument `generateAndValidate` with the one-argument one (id generated
      inside)
      and Task 7 removes the legacy API and may rename `StreamAuthoringRequest` to
      `AuthoringRequest`.
      Note: `app.view.changelogs.ChangelogStream` (a record) already exists; the new
      `app.service.ChangelogStream` enum is a different type, so Tasks 6-7 import only the service
      one.
    - Files: `ChangelogStream.java`, `ChangesetAuthoringService.java`,
      `ChangesetAuthoringServiceTest.java`.
    - Verify:
      `./mvnw -pl liquibase-ui-app -am test -Dtest=ChangesetAuthoringServiceTest -Dsurefire.failIfNoSpecifiedTests=false`;
      DDL/DML resolve to the right folders; DML without root → `CHANGELOG_STREAM_UNAVAILABLE`;
      `a/b`, `..`, `.x`, blank → `INVALID_NAME`; rollback present/absent renders and validates.

- [x] Task 4: Changeset id generator
    - What: `ChangesetIdGenerator` per Assumptions 4–5 (slug, sequence, id with server zone);
      `ChangesetAuthoringService.previewId(...)` reads the stream's ids (inspector on the master)
      and `changesets/` file names and returns the preview; `Clock` injected into the service.
    - Files: `ChangesetIdGenerator.java`, `ChangesetIdGeneratorTest.java`,
      `ChangesetAuthoringService.java`, `ChangesetAuthoringServiceTest.java`.
    - Verify:
      `./mvnw -pl liquibase-ui-app -am test -Dtest='ChangesetIdGeneratorTest,ChangesetAuthoringServiceTest' -Dsurefire.failIfNoSpecifiedTests=false`;
      `Add Orders Table!` → `add-orders-table`; `ÄÖ café` → `ao-cafe`; `!!!` invalid; empty stream
      → `0001`; ids `2026121510-0007-x` + file `2026121609-0009-y.yaml` → `0010`; legacy ids
      ignored; fixed clock `2026-12-16T07:30Z` with zone `Asia/Jakarta` → `2026121614`.

- [x] Task 5: Wire everything under the master lock
    - What: In `generateAndValidate`, under the per-real-path lock: compute the final id, refuse a
      duplicate (`CHANGESET_ID_EXISTS`), derive the file name if not user-set, write the changeset
      file, `withInclude` on the master, validate the master and check the new changeset is listed.
      On any failure delete the new file and restore the original master bytes. Return the final
      id, file and master.
    - Files: `ChangesetAuthoringService.java`, `ChangesetAuthoringServiceTest.java`.
    - Verify: same test command as Task 3; after success the master contains exactly one new
      include and Liquibase lists the changeset with the generated id; a hand-written changeset
      with the same id → `CHANGESET_ID_EXISTS` and nothing changes; broken master, unsupported
      `.sql` master and simulated validation failure leave master bytes identical and no new file;
      two concurrent generates into one master get consecutive sequences and both are included.

- [x] Task 6: Step 1 UI — stream, title, id, file name
    - What: `MetadataStep`: `Select<ChangelogStream> id=authoring-stream` (DDL default, DML item
      disabled without DML root); `TextField id=authoring-title` (required);
      `TextField id=authoring-changeset-id` read-only, refreshed (in `BackgroundTasks`) when the
      stream or title changes; `TextField id=authoring-file-name` replacing `authoring-output`,
      prefilled with id + extension and synced until the user edits it (also follows format
      changes); helper text showing the resolved folder; no-logical-database message; i18n keys.
    - Decision (2026-12-17): `AppArchitectureGuardrailTest` caps views at 250 lines, so two small
      package-private classes were added: `IdPreviewLoader.java` (background id preview, cancels
      stale requests) and `TargetPaths.java` (folder text and file-name extension, no I/O). The
      view now calls `StreamAuthoringRequest` with no rollback yet (Task 7 adds it); the result
      text still says "include this file" until Task 7 rewrites it.
    - Files: `MetadataStep.java`, `AuthoringView.java` (pass the logical database, preview
      callback), `IdPreviewLoader.java`, `TargetPaths.java`, `messages_en.properties`,
      `AuthoringViewTest.java`.
    - Verify:
      `./mvnw -pl liquibase-ui-app -am test -Dtest=AuthoringViewTest -Dsurefire.failIfNoSpecifiedTests=false`.

- [x] Task 7: Step 2 UI — rollback SQL and result
    - What: `TextArea id=authoring-rollback-sql` (optional, min 6 rows) under the migrate SQL, the
      migrate label renamed to "Migrate SQL"; pass it into the request; target and result texts
      name the final id, the new file and the updated master; error notifications use
      `error.<CODE>`. After a successful generate: clear title, comment, SQL and rollback, reset
      the file-name sync and refresh the id preview.
    - Files: `AuthoringView.java`, `messages_en.properties`, `AuthoringViewTest.java`.
    - Verify: `./mvnw -pl liquibase-ui-app -am test`.

- [x] Task 8: Final verification
    - What: full build and a short runtime check.
    - Files: none (PLAN checkboxes only).
    - Verify: `./mvnw clean package`. Run with `java -jar`, create a v10 project (YAML), author a
      DDL
      changeset titled "Create orders" with rollback, then a second DDL one and a DML one;
      Changelogs shows `<hour>-0001-create-orders`, `<hour>-0002-…` in DDL and `<hour>-0001-…` in
      DML;
      Preview of `update` shows the SQL; `rollback` preview shows the rollback SQL.
    - Decision (2026-12-17): ticked with the Preview check **not run**. It needs a connection (vault,
      JDBC driver, database) that was not set up. The rest was verified on `java -jar` against
      throwaway directories: 3 changesets authored, includes and the rollback block on disk,
      Changelogs listing as expected. The legacy `AuthoringRequest`, the 3-argument `checkOutput` and
      `OutputStatus.WRONG_EXTENSION` were removed from `ChangesetAuthoringService` here, with their
      tests, because no caller was left. That file is not in this task's Files list.

## Edge cases and risks

| #   | Risk / edge case                                                                                           | Handling                                                                                                                                                                                                                |
|-----|------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| R1  | Text edit produces a master Liquibase cannot parse (odd YAML layout, CRLF, tabs, trailing comments).       | Recognise only known shapes, else `CHANGELOG_MASTER_UNSUPPORTED`; always re-parse the master and restore original bytes on failure. Preserve the file's line separator.                                                 |
| R2  | Master is `.sql` / `.json`, or missing on disk.                                                            | Refused before writing (`CHANGELOG_MASTER_UNSUPPORTED` / `VALIDATION_FAILED`).                                                                                                                                          |
| R3  | DML stream chosen but logical database has no DML root.                                                    | DML item disabled in UI; service also refuses (`CHANGELOG_STREAM_UNAVAILABLE`).                                                                                                                                         |
| R4  | Path traversal through the file name, or a master path in the descriptor that leaves the project.          | Strict name regex; `requireInside` on both the new file and the master.                                                                                                                                                 |
| R5  | Two users author into the same master at the same time (lost update, same sequence).                       | One critical section per master real path covering id computation, duplicate check, write and master edit. Cross-process edits (e.g. a user's editor) are out of scope; the restore uses the bytes read under the lock. |
| R6  | Partial failure: file written but master edit fails, or vice versa.                                        | Ordered steps with compensation: delete the new file and restore the master bytes in `finally`.                                                                                                                         |
| R7  | Rollback SQL contains `]]>` or YAML-breaking lines.                                                        | Same CDATA splitting and block-scalar indentation as the forward SQL; Liquibase re-parse catches the rest.                                                                                                              |
| R8  | Generated id clashes with an existing changeset id in the stream (e.g. hand-written).                      | Duplicate check across all changesets in the stream (any author, any file) → `CHANGESET_ID_EXISTS`, nothing written.                                                                                                    |
| R9  | Preview id is stale at Generate (hour rolled over, another user took the sequence).                        | Final id recomputed under the lock; a synced file name follows it; the result shows the final id. A user-edited file name is kept as typed.                                                                             |
| R10 | Files in `changesets/` not yet included in the master (e.g. v10 `0001-example.*`, or files added by hand). | Sequence also scans file names; non-matching names (like `0001-example.yaml`) are ignored.                                                                                                                              |
| R11 | Server time zone differs between nodes or changes.                                                         | Single server today; the zone is `ZoneId.systemDefault()`. Documented, not handled further.                                                                                                                             |
| R12 | Listing a large stream on every preview is slow.                                                           | Preview runs in `BackgroundTasks`, debounced to stream/title changes (title on blur / `ValueChangeMode.LAZY`).                                                                                                          |
| R13 | Blocking I/O on the UI thread.                                                                             | Unchanged: everything through `BackgroundTasks`, UI updates in `UI.access`.                                                                                                                                             |
| R14 | Other screens show stale changelog data after authoring.                                                   | Check during Task 5 whether Changelogs/Overview cache parsed changelogs; if they do, reuse the existing rescan/refresh hook rather than adding a new one.                                                               |

## Test plan

Acceptance criteria for v11 (D1: defined here, no PRD):

- [ ] AC1: Step 1 has a required Stream select with DDL and DML; DDL is preselected.
    - Tested in: Task 6
    - How: `AuthoringViewTest` reads `authoring-stream` items and value.
- [ ] AC2: Step 1 asks only for a file name; the folder is derived from the stream
  (`<master dir>/changesets/`) and shown as helper text.
    - Tested in: Task 3, Task 6
    - How: service test resolves DDL/DML paths; view test checks the helper text changes with the
      stream.
- [ ] AC3: File names with `/`, `\`, `..`, a leading dot or blank are refused inline; the format's
  extension is appended when missing.
    - Tested in: Task 3, Task 6
    - How: parameterised service test (`INVALID_NAME`); view test asserts the field is invalid and
      step 2 is not shown.
- [ ] AC4: DML cannot be chosen when the selected logical database has no DML changelog.
    - Tested in: Task 3, Task 6
    - How: view test with a DDL-only project: DML item disabled; service test:
      `CHANGELOG_STREAM_UNAVAILABLE`.
- [ ] AC5: Step 2 has a migrate SQL text area (required) and a rollback SQL text area (optional).
    - Tested in: Task 7
    - How: view test: both present; empty migrate blocks Generate; empty rollback does not.
- [ ] AC6: Rollback SQL, when given, is written as the changeset's rollback in XML and YAML; when
  empty, no rollback block is written.
    - Tested in: Task 1, Task 3
    - How: service test checks file contents and that Liquibase parses the changeset's rollback.
- [ ] AC7: After Generate, the new file is included at the end of the stream's master changelog
  (`db.changelog-master.yaml|xml`) with `relativeToChangelogFile: true`, and Liquibase lists the new
  changeset from the master.
    - Tested in: Task 5, Task 7
    - How: service test re-parses the master; view test on a v10-scaffolded temp project checks the
      master text and listed changesets.
- [ ] AC8: Existing master content (other includes, comments) is preserved.
    - Tested in: Task 2, Task 5
    - How: editor test on the v10 scaffold masters and populated masters; byte comparison of
      untouched lines.
- [ ] AC9: If writing, wiring or validation fails, no new file is left and the master is
  byte-for-byte unchanged; the user sees an `error.<CODE>` or the "invalid changelog" result.
    - Tested in: Task 5, Task 7
    - How: inject failures (unsupported master, broken master, invalid SQL content); compare master
      bytes and file existence.
- [ ] AC10: Concurrent generates into the same master both end up included, with different
  sequences.
    - Tested in: Task 5
    - How: two threads call `generateAndValidate` on one temp project; master lists both changesets
      with consecutive sequences.
- [ ] AC11: The changeset id is generated as `<YYYYMMDDHH>-<sequence>-<title>` (server time zone,
  4-digit per-stream sequence, slugified title) and cannot be edited.
    - Tested in: Task 4, Task 6
    - How: `ChangesetIdGeneratorTest` with a fixed clock and zone; view test asserts
      `authoring-changeset-id` is read-only and shows the expected preview.
- [ ] AC12: Step 1 has a required Title field; a title with no usable characters is refused inline.
    - Tested in: Task 4, Task 6
    - How: generator test for empty slugs; view test asserts the field is invalid and step 2 is not
      shown.
- [ ] AC13: An id that already exists in the stream is refused and nothing is written.
    - Tested in: Task 5
    - How: hand-write a changeset with the next id into the stream; Generate gives
      `CHANGESET_ID_EXISTS`; master bytes unchanged, no new file.
- [ ] AC14: The file name is prefilled with the id plus extension and follows id, stream and format
  changes until the user edits it; an edited name is kept.
    - Tested in: Task 6, Task 5
    - How: view test changes title/stream/format before and after editing the file name; service
      test checks the synced name follows the final id.

## Open questions

None. All questions were answered on 2026-12-16 (D1–D9). Task 1 may still change template or
listing details (R1, R8); any change will be noted here before Task 2 starts.

## Task 1 spike note (2026-12-16)

Scratch test (3 cases, deleted, not committed) ran the planned text edits through
`LiquibaseChangelogInspector.validate` + `inspect` on the v10 scaffold masters. All passed.

| Case                                                                                                                                           | Result                                                                                                                                                                                                                    |
|------------------------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| YAML master: `databaseChangeLog: []` line replaced by `databaseChangeLog:` + include; the scaffold's trailing comment lines kept               | Valid. Lists the changeset.                                                                                                                                                                                               |
| YAML master: second include appended at the end of the file (after those comment lines), 2-space indent                                        | Valid. Lists both, in include order.                                                                                                                                                                                      |
| XML master: include inserted before the last `</databaseChangeLog>`; the commented-out `<include>` inside the scaffold comment is not affected | Valid. Lists both, in include order.                                                                                                                                                                                      |
| Mixed includes: YAML master → XML changeset, XML master → YAML changeset                                                                       | Valid both ways.                                                                                                                                                                                                          |
| YAML changeset with `rollback:` → `- sql:` → `sql: \|` block; XML `<rollback><![CDATA[...]]></rollback>`                                       | Parsed. `rollbackAvailable=true`; no rollback block gives `false`.                                                                                                                                                        |
| Key of a listed changeset                                                                                                                      | `ChangesetKey(path, author, id)`; `path` is project-root relative (`ddl/changesets/<file>`), `id` is the changeset id, so the duplicate check and sequence scan can read ids from `inspect(...)` with no new engine code. |

Consequences for the next tasks: no change to Assumptions 5-10, R1 or R8, and no template change.
Not covered by the spike, so Task 2's tests must cover them: CRLF masters, tab or 4-space
indents, `.sql` / `.json` masters, a `databaseChangeLog` that is not the last top-level key.
`inspect` throws `IllegalArgumentException` on an unparsable master, while `validate` returns a
result; Task 5 should use `validate` for the post-edit check and `inspect` only after it passed.
