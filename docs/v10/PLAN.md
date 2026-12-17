# PLAN — liquibase-ui v10 / New project from template on First launch

| Field            | Value                                                                   |
|------------------|-------------------------------------------------------------------------|
| **Version**      | docs/v10: scaffold a new project with a valid DDL/DML structure         |
| **Builds on**    | [docs/v9](../v9/), [docs/v8](../v8/), [docs/v7](../v7/) (Vaadin server) |
| **Status**       | Approved 2026-12-16 (decisions D1–D6 below)                             |
| **Last updated** | 2026-12-16                                                              |
| **PRD / TECH**   | None on purpose (D1). This PLAN is the spec for v10                     |

## Skills (load before building each task)

- Always: `.claude/skills/spring-boot/SKILL.md` (ignore REST/JPA/OpenAPI),
  `.claude/skills/design-patterns/SKILL.md`.
- UI tasks (6, 7): `views-and-navigation`, `reusable-components`, `vaadin-layouts`,
  `forms-and-validation`,
  `i18n-localization`, `vaadin-aura-design-system`, `security`, `ui-unit-testing`.
- Test tasks: `jacoco/SKILL.md`.

## Decisions (2026-12-16)

| #  | Question                           | Decision                                                                                                                                                                                                                       |
|----|------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| D1 | Write a PRD/TECH for v10?          | No. This PLAN is enough. AC1–AC10 below are the acceptance criteria.                                                                                                                                                           |
| D2 | Who may create a project?          | **ADMIN only**: the button is hidden from OPERATORs and the server checks the role again.                                                                                                                                      |
| D3 | What does "empty content" mean?    | **Option (b)**: each master changelog has **no changesets**, so nothing is recorded in the tracking tables until a real change is added. Each stream also gets an example changeset file that the master does **not** include. |
| D4 | Which fields does the dialog have? | Four, **all mandatory**: directory name, logical database name, changeset author, changelog format.                                                                                                                            |
| D5 | Where is the project created?      | Always directly under the workspace root.                                                                                                                                                                                      |
| D6 | Run `git init`?                    | No.                                                                                                                                                                                                                            |

---

## Summary

First launch (`FirstLaunchView`, route `""`) can open a folder that already exists. If that folder
has
no `liquibase-ui.yaml`, it can write a bare descriptor with one `dev` environment and no logical
database. Users still have to create the changelog folders and master files themselves, then
register them on the Connections screen before Overview, Changelogs or Data fixes show anything.

v10 adds an ADMIN-only **New project…** button to First launch. It opens a dialog with four required
fields: **directory name** (also the project name), **logical database name**, **changeset author**
and **changelog format** (YAML, XML or SQL). Below the fields, the dialog lists the files it will
create. On confirm, the server creates `<workspace-root>/<name>/` (example with YAML):

```text
<name>/
├── liquibase-ui.yaml                     # project "<name>", env "dev" (rank 1), logical database "<db>"
├── ddl/
│   ├── db.changelog-master.yaml          # databaseChangeLog: [] + a commented-out include of the example
│   └── changesets/
│       └── 0001-example.yaml             # NOT included: changeSet ddl-0001-example, author <author>, empty body
└── dml/
    ├── db.changelog-master.yaml
    └── changesets/
        └── 0001-example.yaml             # NOT included: changeSet dml-0001-example, author <author>, empty body
```

The logical database points `changelogs.ddl` at `ddl/db.changelog-master.<ext>` and
`changelogs.dml` at `dml/db.changelog-master.<ext>`. Those are separate roots, as `ChangelogRoots`
requires, so DDL is tracked in `DATABASECHANGELOG` and DML in `DATABASECHANGELOG_DML` (docs/v2
§2.2). Because the masters contain no changesets, Overview, Changelogs and Data fixes show their
existing "no changesets" empty states, and running `update` records nothing. To start, a user adds
SQL to the example file and uncomments its include line, or uses Authoring. The new project then
opens in the session and the browser goes to Overview, the same way **Open project…** does.

## Assumptions

1. **Directory name rule.** `^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$`. This rules out `/`, `\`, `..`,
   names that start with a dot (the picker hides those folders) and empty names. If the target
   already exists, the request is refused (`PROJECT_ALREADY_EXISTS`). Existing folders are never
   reused or merged into. Turning an existing folder into a project still goes through **Open
   project… → Initialize**, which stays as it is.
2. **Logical database name rule.** The same rule as the domain (`Environment.normalizedName`:
   trimmed, not empty, at most 100 code points). It is prefilled with `main` but cannot be left
   empty.
3. **Author rule.** Trimmed, not empty, at most 64 characters, no line breaks and no `:`. A colon
   would break the `--changeset author:id` header in SQL files. It is prefilled with the logged-in
   username (`AuthenticationContext.getPrincipalName()`) but cannot be left empty.
4. **Format.** A required `Select` with `YAML` (preselected), `XML` and `SQL`, defined by a new core
   enum `ChangelogFormat`. The existing app-level `AuthoringFormat` is not reused or changed.
    - YAML: masters and examples in `.yaml`.
    - XML: masters and examples in `.xml` (`databaseChangeLog` element with the 4.x XSD header).
    - SQL: example files are formatted SQL (`--liquibase formatted sql`, `--changeset author:id`,
      `--comment`, no statements). The **masters stay YAML**, because a formatted SQL file cannot
      reliably act as an include master in Liquibase 4.x. Task 1 confirms this.
5. **Example files are not included.** Liquibase never parses them until a user uncomments the
   include line, so their empty body cannot fail validation. Their changeset ids are
   `ddl-0001-example` and `dml-0001-example`.
6. **Descriptor defaults:** environment `dev` (rank 1, not protected), the same as today's
   `initialize`, plus the one logical database. No connection is created, because connections still
   need an ADMIN and a credential on the Connections screen.
7. **Atomic outcome.** All files are written into a hidden temp folder (`.<name>.tmp-<uuid>`) inside
   the workspace root, which is then moved to `<name>` in one step. If any step fails, the temp
   folder is deleted and nothing visible is left behind. The descriptor is saved after the move. If
   saving fails, the new folder is deleted.
8. **Templates** live in the store module as classpath resources, one set per format. They are plain
   text with `${changesetId}` / `${author}` / `${exampleFile}` placeholders, filled by simple
   replacement after escaping for the target format (XML attribute escaping, YAML quoted scalar). No
   template engine dependency.

## Impact analysis

### Files to be created

| File                                                                                                  | Purpose                                                                                                                                                                                                                  |
|-------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/domain/project/ChangelogFormat.java`      | Enum `YAML`, `XML`, `SQL` with the master and example file extensions.                                                                                                                                                   |
| `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/domain/project/ProjectScaffold.java`      | Record: directory name, logical database name, author, format. Validates Assumptions 1–3 and exposes the relative layout (`ddlMaster()`, `dmlMaster()`, `ddlExample()`, `dmlExample()`, `files()`). Pure domain, no I/O. |
| `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/port/ProjectScaffolder.java`              | Port: `Path writeSkeleton(Path workspaceRoot, ProjectScaffold scaffold)` and `void discard(Path workspaceRoot, Path projectRoot)`.                                                                                       |
| `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/project/ProjectSkeletonWriter.java`     | Adapter for `ProjectScaffolder`: temp folder, template rendering with escaping, atomic move, cleanup on failure, confinement to the workspace root.                                                                      |
| `liquibase-ui-store/src/main/resources/scaffold/yaml/{master,example}.yaml`                           | YAML templates.                                                                                                                                                                                                          |
| `liquibase-ui-store/src/main/resources/scaffold/xml/{master,example}.xml`                             | XML templates.                                                                                                                                                                                                           |
| `liquibase-ui-store/src/main/resources/scaffold/sql/{master.yaml,example.sql}`                        | SQL format: YAML master plus formatted SQL example.                                                                                                                                                                      |
| `liquibase-ui-core/src/test/java/io/github/liquibaseui/core/domain/project/ProjectScaffoldTest.java`  | Field rules and layout per format.                                                                                                                                                                                       |
| `liquibase-ui-core/src/test/java/io/github/liquibaseui/core/service/ProjectServiceTest.java`          | `scaffold()` orchestration with fake ports (does not exist yet).                                                                                                                                                         |
| `liquibase-ui-store/src/test/java/io/github/liquibaseui/store/project/ProjectSkeletonWriterTest.java` | Files and contents on disk per format, escaping, refusing an existing folder, cleanup on failure.                                                                                                                        |
| `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/firstlaunch/NewProjectDialog.java`     | `Dialog` with four required fields bound with `Binder`, a live read-only file list, Create/Cancel.                                                                                                                       |
| `liquibase-ui-app/src/test/java/io/github/liquibaseui/app/view/firstlaunch/NewProjectDialogTest.java` | Browserless tests of the dialog's fields and validation.                                                                                                                                                                 |

### Files to be modified

| File                                                                                                     | Reason                                                                                                                                                                                                                                                                                                             |
|----------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `liquibase-ui-core/.../error/ErrorCode.java`                                                             | Add `PROJECT_NAME_INVALID` and `PROJECT_ALREADY_EXISTS`. Invalid author or logical database names reuse `VALIDATION_FAILED`.                                                                                                                                                                                       |
| `liquibase-ui-core/.../service/ProjectService.java`                                                      | New `Project scaffold(Path workspaceRoot, ProjectScaffold scaffold)`: calls `ProjectScaffolder.writeSkeleton`, builds the `Project` (`dev` env, one logical database with relative DDL and DML roots), saves it with `projectRepository.save`, and calls `discard` if saving fails. Constructor gets the new port. |
| `liquibase-ui-app/.../config/CoreServiceConfiguration.java`                                              | Wire `ProjectSkeletonWriter` as the `ProjectScaffolder` bean and pass it to `ProjectService`.                                                                                                                                                                                                                      |
| `liquibase-ui-app/.../view/firstlaunch/FirstLaunchView.java`                                             | ADMIN-only **New project…** button (`id=new-project`), opens the dialog, checks the role on the server, runs the scaffold in `BackgroundTasks`, then `enter(project, folder)`. Shows typed errors.                                                                                                                 |
| `liquibase-ui-app/.../view/firstlaunch/ProjectOpening.java`                                              | `Project scaffold(ProjectScaffold scaffold)`: delegates to the service and confines the resulting real path to the workspace root.                                                                                                                                                                                 |
| `liquibase-ui-app/src/main/resources/i18n/messages_en.properties`                                        | `firstlaunch.newProject.*` keys (button, header, four field labels and helpers, format item labels, file list title, create, cancel), `error.PROJECT_NAME_INVALID`, `error.PROJECT_ALREADY_EXISTS`.                                                                                                                |
| `liquibase-ui-app/src/test/java/.../view/firstlaunch/FirstLaunchViewTest.java`                           | End-to-end browserless scenarios for AC1 and AC5–AC10.                                                                                                                                                                                                                                                             |
| `liquibase-ui-app/src/main/resources/META-INF/resources/styles/…` (the existing first-launch stylesheet) | Only if the file list needs styling. `--lbui-*`/Aura tokens only.                                                                                                                                                                                                                                                  |
| Other `ProjectService` construction sites in tests                                                       | Constructor signature change (found with `grep -rn "new ProjectService("` in Task 3).                                                                                                                                                                                                                              |

### Files that must NOT be touched

- `ProjectDescriptorRepository` and the `ProjectRepository` port. The descriptor is still written
  only through the existing `save()`.
- `WorkspaceFolderPicker` (reused through its static helpers, not changed).
- The existing Initialize flow (`confirmInitialize`, `ProjectOpening.initialize`) and its i18n keys.
- `ChangesetAuthoringService` / `AuthoringFormat` and the Authoring view.
- `liquibase-ui-engine`, `liquibase-ui-cli`, `liquibase-ui-dist`.
- Other `docs/vN` trees and the legacy JavaFX code.

### New dependencies

None. Templates are rendered with `String.replace`. Jackson YAML is already in the store module.

---

## Implementation steps

- [x] Task 1: Spike: Liquibase accepts empty masters in every format
    - What: Write the templates by hand into a temp folder for YAML, XML and SQL. For each, confirm
      that the existing `ChangelogService.list(...)` (through the engine `ChangelogInspector`)
      parses both masters and returns **zero** changesets, and that `update-sql` preview on an empty
      master produces no changeset SQL. Also check:
        - that uncommenting the include of the example makes `list(...)` return exactly one
          changeset
          with the expected id and author, and that an example with an empty body is accepted once
          included (YAML `changes: []`, XML no change elements, SQL a header only). If it is not,
          the
          template gets a commented placeholder statement instead;
        - that a formatted SQL master is indeed unsuitable, which confirms Assumption 4.
          Write the outcome as a note at the end of this PLAN.
    - Files: scratch test only (not committed), PLAN.md note.
    - Verify: the spike test passes for all three formats; the note is written.

- [x] Task 2: Core domain and port
    - What: `ChangelogFormat` enum; `ProjectScaffold` record (rules from Assumptions 1–3, layout per
      format); `ProjectScaffolder` port; two new `ErrorCode` values.
    - Files: `ChangelogFormat.java`, `ProjectScaffold.java`, `ProjectScaffolder.java`,
      `ErrorCode.java`, `ProjectScaffoldTest.java`.
    - Verify: `./mvnw -pl liquibase-ui-core test`. Invalid names (`..`, `a/b`, `.x`, blank, 65
      characters, `C:`) give `PROJECT_NAME_INVALID`. Blank or over-length logical database names and
      authors that are blank, multi-line or contain `:` give `VALIDATION_FAILED`. A null format is
      refused. `files()` lists the six expected paths for each format, with the SQL format having
      `.yaml` masters and `.sql` examples.

- [x] Task 3: Core service method
    - What: `ProjectService.scaffold(...)`: writes the skeleton through the port, builds the
      `Project`
      (`dev` env rank 1, logical database `<db>` with relative DDL and DML master paths), saves it
      with
      `projectRepository.save`, and calls `discard` if saving fails. Update the constructor call
      sites.
    - Files: `ProjectService.java`, `ProjectServiceTest.java`, test call sites of
      `new ProjectService(`.
    - Verify: `./mvnw -pl liquibase-ui-core test`. The fake scaffolder and repository see the
      expected calls; the saved project has the right name, environment and roots; a failing save
      triggers `discard`; `PROJECT_ALREADY_EXISTS` from the port leads to no save.

- [x] Task 4: Store adapter
    - What: `ProjectSkeletonWriter`: refuse if `<root>/<name>` exists (`PROJECT_ALREADY_EXISTS`),
      write into a hidden temp folder, render the templates for the chosen format (escaping the
      author for XML and YAML), move into place with `ATOMIC_MOVE` (falling back to a plain move
      without `REPLACE_EXISTING` if atomic moves are unsupported), and delete the temp folder in
      `finally` on failure. `discard` deletes only a project root inside the workspace that this
      writer created. Every path is confined with `toRealPath()`.
    - Files: `ProjectSkeletonWriter.java`, the templates under `src/main/resources/scaffold/`,
      `ProjectSkeletonWriterTest.java`.
    - Verify: `./mvnw -pl liquibase-ui-store -am test`. For each format, the expected tree and file
      contents; masters have no changesets; examples carry the author and id. An author containing
      `<`, `&`, `"` or `'` renders as valid XML and YAML. An existing folder is refused and left
      unchanged. A simulated write failure leaves no `<name>` and no temp folder.

- [x] Task 5: Wiring and `ProjectOpening`
    - What: `ProjectScaffolder` bean in `CoreServiceConfiguration`; `ProjectOpening.scaffold(...)`.
    - Files: `CoreServiceConfiguration.java`, `ProjectOpening.java`.
    - Verify: `./mvnw -pl liquibase-ui-app -am -DskipTests package` compiles; the existing
      `FirstLaunchViewTest` is still green.

- [x] Task 6: New project dialog
    - What: `NewProjectDialog` (`id=new-project-dialog`), built as a `FormLayout` with these fields:
        - `TextField id=new-project-name` (empty);
        - `TextField id=new-project-database` (prefilled `main`);
        - `TextField id=new-project-author` (prefilled with the login name);
        - `Select<ChangelogFormat> id=new-project-format` (preselected YAML, no empty item).

      All four are bound with `Binder.asRequired(...)` plus validators that apply the same rules as
      `ProjectScaffold`, with i18n messages. A read-only list (`id=new-project-files`) shows the six
      relative paths and updates on name and format changes. **Create** (`id=new-project-create`,
      primary) is enabled only while the Binder is valid. **Cancel** closes the dialog. The dialog
      returns a `ProjectScaffold` through a callback and does not call services itself. Add the i18n
      keys.
    - Files: `NewProjectDialog.java`, `messages_en.properties`, `NewProjectDialogTest.java`,
      stylesheet only if needed.
    - Verify:
      `./mvnw -pl liquibase-ui-app -am test -Dtest=NewProjectDialogTest -Dsurefire.failIfNoSpecifiedTests=false`.
      Clearing any field disables Create and shows its error. Changing the format to XML or SQL
      updates the file list.

- [x] Task 7: First launch integration and UI tests
    - What: In `FirstLaunchView`, add an ADMIN-only `id=new-project` button next to **Open
      project…**. On Create, call `requireAdmin()`, then `opening.scaffold(...)` in
      `BackgroundTasks`, close the dialog and call `enter(...)`. A `CoreException` keeps the dialog
      open and shows `error.<CODE>` on the relevant field (the name field for the two project
      codes).
      Extend `FirstLaunchViewTest` to cover AC1 and AC5–AC10.
    - Files: `FirstLaunchView.java`, `FirstLaunchViewTest.java`.
    - Verify: `./mvnw -pl liquibase-ui-app -am test`.

- [x] Task 8: Final verification
    - What: full build and a short runtime check.
    - Files: none (PLAN checkboxes only).
    - Verify: `./mvnw clean package`. Run the app with `java -jar`, log in as ADMIN and create
      `demo-project` (logical database `orders`, format XML). You land on Overview with `orders`
      listed and the "no changesets" empty state. Changelogs shows empty DDL and DML streams. Log in
      as OPERATOR and confirm the button is absent.

## Edge cases and risks

| #   | Risk / edge case                                                                                                                | Handling                                                                                                                                                                                 |
|-----|---------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| R1  | Liquibase or the existing readers reject an empty master (`databaseChangeLog: []`, empty XML root).                             | Task 1 spike for every format before any code. The screens already have "no changesets" empty states (`overview.matrix.empty`, `datafixes.empty`, `promote.gate.empty`).                 |
| R2  | An example changeset with an empty body fails once the user includes it.                                                        | Task 1 checks this. If it fails, the template gets a commented placeholder statement and a note to replace it.                                                                           |
| R3  | Formatted SQL cannot act as a master.                                                                                           | SQL format keeps the masters in YAML (Assumption 4). Task 1 confirms.                                                                                                                    |
| R4  | Path traversal or escaping the workspace through the name (`..`, `/`, `\`, drive letters, Unicode separators).                  | Strict allowlist regex in the core and in the Binder, plus `requireInside` / `toRealPath()` confinement in the adapter.                                                                  |
| R5  | Template injection through the author or logical database name (XML/YAML special characters, line breaks, `:` in a SQL header). | Validation in `ProjectScaffold` (no line breaks, no `:` in the author) plus escaping per format in the writer. The logical database name goes only into the descriptor, through Jackson. |
| R6  | Two users create the same name at the same moment.                                                                              | The move without `REPLACE_EXISTING` fails for the second user, which gets `PROJECT_ALREADY_EXISTS`, and that user's temp folder is cleaned up.                                           |
| R7  | Partial write (disk full, permission denied).                                                                                   | Temp folder plus atomic move, cleanup in `finally`. The descriptor is saved only after the move, and a failed save calls `discard`.                                                      |
| R8  | Filesystem without atomic move support (some network mounts).                                                                   | Catch `AtomicMoveNotSupportedException` and fall back to a plain move. The existence check still prevents overwriting.                                                                   |
| R9  | Case-insensitive filesystems (`Demo` vs `demo` on macOS).                                                                       | `Files.exists` on the real filesystem already reports the clash.                                                                                                                         |
| R10 | Blocking file I/O on the UI thread.                                                                                             | All writes go through `BackgroundTasks`. The UI is updated only in `UI.access`.                                                                                                          |
| R11 | OPERATOR calls the action without the button (a crafted request).                                                               | `requireAdmin()` check on the server before scaffolding, as for import and rescan (D2).                                                                                                  |
| R12 | Secrets in the descriptor.                                                                                                      | Nothing secret is written. No connection or credential is created.                                                                                                                       |
| R13 | Hidden temp folder shows up in the picker.                                                                                      | The picker already hides dot-folders. The temp folder only exists while the request runs.                                                                                                |

## Test plan

Acceptance criteria for v10 (D1: defined here, no PRD):

- [x] AC1: An ADMIN sees a **New project…** button on First launch. An OPERATOR does not, and the
  server refuses the action for an OPERATOR.
    - Tested in: Task 7
    - How: `FirstLaunchViewTest` logged in as each role: button visible or absent; calling the
      create handler as OPERATOR shows `error.ACCESS_DENIED` and creates no folder.
- [x] AC2: The dialog has four mandatory fields (directory name, logical database name, changeset
  author, changelog format) and lists the files that will be created.
    - Tested in: Task 6
    - How: `NewProjectDialogTest`: the four fields are present and required; the default values are
      `main`, the login name and YAML; the file list shows six paths and follows format changes.
- [x] AC3: Create stays disabled while any field is empty or invalid, and each invalid field shows
  an inline message.
    - Tested in: Task 2 (domain), Task 6 (UI)
    - How: `ProjectScaffoldTest` parameterized cases; `NewProjectDialogTest` clears or sets invalid
      values in each field and asserts the field is invalid and Create is disabled.
- [x] AC4: Invalid directory names (empty, `..`, containing `/` or `\`, starting with `.`, longer
  than 64 characters) are refused.
    - Tested in: Task 2, Task 6
    - How: domain parameterized test (`PROJECT_NAME_INVALID`) and Binder validator test.
- [x] AC5: Confirming creates `<workspace>/<name>/` with `liquibase-ui.yaml`, `ddl/` and `dml/`
  masters, and one example changeset file per stream, in the chosen format.
    - Tested in: Task 4 (each format), Task 7 (UI happy path)
    - How: `ProjectSkeletonWriterTest` checks the tree and contents for YAML, XML and SQL; the UI
      test checks the tree on the test workspace.
- [x] AC6: The descriptor defines project `<name>`, environment `dev` (rank 1) and the entered
  logical database with separate DDL and DML changelog roots.
    - Tested in: Task 3, Task 7
    - How: `ProjectServiceTest` checks the saved `Project`; the UI test reloads it with
      `ProjectService.open` and checks the roots.
- [x] AC7: The generated DDL and DML masters are valid for Liquibase and contain no changesets; the
  example files carry the entered author and are not included.
    - Tested in: Task 1, Task 4, Task 7
    - How: `ChangelogService.list(...)` on both roots returns an empty list; the example files
      contain `ddl-0001-example` / `dml-0001-example` and the author; the master contains the
      include only as a comment.
- [x] AC8: After creation the project opens in the session and the browser goes to Overview.
    - Tested in: Task 7
    - How: assert `ProjectSession` holds the project and the current view is `OverviewView`.
- [x] AC9: If the target directory already exists, nothing is written or changed and the dialog
  shows `error.PROJECT_ALREADY_EXISTS`.
    - Tested in: Task 4, Task 7
    - How: pre-create the folder with a marker file; after Create the marker is unchanged, no
      descriptor exists, the dialog is still open and shows the error.
- [x] AC10: A failed creation leaves no partial project or temp folder in the workspace.
    - Tested in: Task 3, Task 4
    - How: inject a failing write (read-only subfolder) and a failing descriptor save (fake
      repository); assert that neither `<name>` nor `.<name>.tmp-*` exists.

## Open questions

None. All questions were answered on 2026-12-16 (D1–D6). Task 1 may still change the template
details (R1–R3). Any change will be noted here before Task 2 starts.

## Task 1 spike note (2026-12-16)

Run with Liquibase 4.32.0 and H2 in memory, through the real `LiquibaseChangelogInspector` (what
`ChangelogService.list` calls) and the Liquibase `update-sql` / `update` commands, for DDL
(`DATABASECHANGELOG`) and DML (`DATABASECHANGELOG_DML`) in YAML, XML and SQL. 11 cases, all pass.

| Check | YAML | XML | SQL (YAML master + `.sql` example) |
|-------|------|-----|------------------------------------|
| Empty master validates and `inspect` returns 0 changesets | yes | yes | yes |
| `update-sql` on the empty master has no changeset SQL (only the tracking and lock table setup) | yes | yes | yes |
| `update` on the empty master leaves 0 rows in the tracking table | yes | yes | yes |
| Uncommenting the include: `inspect` returns exactly 1 changeset with the expected id, author and path | yes | yes | yes |
| `update` accepts the included example | yes, with `changes: []` | yes, with no change elements | **only with a comment line in the body** (see below) |

**R1 (empty masters): no change needed.** `databaseChangeLog: []` and an XML root that holds only a
comment are accepted. The XML header with `dbchangelog-latest.xsd` resolves offline.

**R2 (empty example body): one change, SQL format only.** A header-only SQL example
(`--changeset` + `--comment:`) is accepted by `inspect` but rejected by `update` once included:
`'sql' is required`. A body with one extra comment line is accepted, and so is a real statement.
Also accepted: `-- SELECT 1;` and `/* TODO */`. Decision for Task 4: `example.sql` ends with the line
`-- TODO: replace this comment with your SQL statements.` YAML and XML templates stay empty
(`changes: []` / no change elements). A comment-only changeset may be rejected by some engines
once executed (for example an "empty query" error). That only matters after a user includes the
example without editing it.

**R3 / Assumption 4 (SQL master): confirmed.** A formatted SQL master containing
`--include file:changesets/0001-example.sql relativeToChangelogFile:true` parses with 0
changesets, so Liquibase ignores the include line **without an error**. A formatted SQL master can
therefore not act as an include master. The SQL format keeps YAML masters, as planned.

Template details settled for Task 4:

- YAML master: `databaseChangeLog: []`, then the commented include lines
  (`file: changesets/0001-example.yaml`, `relativeToChangelogFile: true`).
- XML master: the 4.x header, then the include as an XML comment only.
- YAML master for the SQL format: the same, with `changesets/0001-example.sql`.
- Recorded changeset path is `<stream>/changesets/0001-example.<ext>`, relative to the project root.

No change to D1–D6, the file list, or other tasks.
