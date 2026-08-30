# Implementation Plan — docs/v3 (M3)

## Summary

This feature will deliver the full M3 scope in `docs/v3`: a mockup-aligned JavaFX workbench (screens
1–9 + First launch stub), plus MongoDB support, rollback planning/execution safety, and lock
inspection/release with auditability.  
No PRD/TECH contradiction found, but one interpretation choice is required: PRD has no explicit
“AC1…ACn”, so this plan treats all 65 unchecked requirement bullets in `PRD.md` as acceptance
criteria for traceability.

## Assumptions

- Existing `docs/v3/PLAN.md` is replaced by this expanded, fully traceable plan.
- `AGENTS.md` is not present in the repo; implementation conventions are taken from current code
  patterns and `.claude/CLAUDE.md`.
- Inherited v1/v2 contracts remain binding unless PRD v3 explicitly overrides them.
- JavaFX UI automation can be added with TestFX (or equivalent) in test scope.
- MongoDB Liquibase extension artifacts remain externally supplied at runtime (not bundled), but may
  be used in integration tests.

## Impact analysis

### Files to be created (purpose)

- `liquibase-ui-app/src/main/resources/fxml/overview-view.fxml` — mockup 1 screen.
- `liquibase-ui-app/src/main/resources/fxml/changelogs-view.fxml` — mockup 2 screen.
- `liquibase-ui-app/src/main/resources/fxml/promote-ddl-view.fxml` — mockup 3 screen.
- `liquibase-ui-app/src/main/resources/fxml/data-fixes-view.fxml` — mockup 4 screen.
- `liquibase-ui-app/src/main/resources/fxml/rollback-view.fxml` — mockup 5 screen.
- `liquibase-ui-app/src/main/resources/fxml/locks-view.fxml` — mockup 7 screen.
- `liquibase-ui-app/src/main/resources/fxml/drivers-view.fxml` — mockup 8 screen replacement target.
- `liquibase-ui-app/src/main/resources/fxml/first-launch-stub-view.fxml` — FR-UI-03 stub.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/OverviewController.java`
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/ChangelogsController.java`
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/PromoteDdlController.java`
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/DataFixesController.java`
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/RollbackController.java`
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/LocksController.java`
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/FirstLaunchController.java`
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/PageHeader.java` — reusable
  page chrome.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/SidebarProjectCard.java` —
  reusable sidebar project card.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/control/StatusChip.java` —
  icon+label+style state chip.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/RollbackService.java`
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/LockService.java`
- `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/mongodb/MongoDbEngineAdapter.java`
- `liquibase-ui-engine/src/test/java/.../MongoDbEngineAdapterTest.java`
- `liquibase-ui-engine/src/test/java/.../MongoDbEngineAdapterContainersTest.java`
- New app/core/store test classes for shell nav, rollback, locks, drivers, and descriptor Mongo
  shape.

### Files to be modified (reason)

- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/NavigationShell.java` —
  replace 5-button stub with grouped mockup sidebar + destination routing + header.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/viewmodel/ProjectStateViewModel.java` —
  logical DB selector, nav badge counts, vault state, rollback/lock screen state.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/ConnectionsViewController.java` —
  JDBC vs Mongo detail form and test-connection behavior.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/DriverInventoryController.java` —
  inventory table + missing bundle alert + rescan.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/AuditLogController.java` — compact
  row layout + detail expansion + export wiring.
- `liquibase-ui-app/src/main/resources/fxml/connections-view.fxml` — master-detail layout.
- `liquibase-ui-app/src/main/resources/fxml/audit-log-view.fxml` — compact row UI.
- `liquibase-ui-app/src/main/resources/css/app.css` — mockup tokens/classes.
- `liquibase-ui-app/src/main/resources/i18n/messages_en.properties` — shell and screen copy keys.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/domain/project/EngineType.java` — add
  MongoDB.
-
`liquibase-ui-core/src/main/java/io/github/liquibaseui/core/domain/project/ConnectionEndpoint.java` (+
related project/domain classes) — Mongo endpoint model support.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/domain/operation/OperationType.java` —
  rollback/release-lock operation types.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/error/ErrorCode.java` — extension
  incompatibility + rollback/lock-specific failures.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/port/MigrationEngine.java` and related
  ports — rollback/lock operations.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/OperationPlanner.java` —
  rollback plan creation.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/ExecutionService.java` —
  rollback/release audit flow.
- `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/jdbc/JdbcConnectionTester.java` —
  capability-aware tester strategy.
-
`liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/artifact/FileSystemArtifactRegistry.java` —
extension bundle compatibility checks.
-
`liquibase-ui-store/src/main/java/io/github/liquibaseui/store/project/ProjectDescriptorRepository.java` —
YAML shape for Mongo endpoint + bundle refs.
- Module POMs (`liquibase-ui-app/pom.xml`, `liquibase-ui-engine/pom.xml`, root/test BOM usage as
  needed) for added test/runtime libs.

### Files that must NOT be touched

- `docs/v1/**`, `docs/v2/**`, `docs/v4/**`, `docs/v5/**`, `docs/v6/**`
- `liquibase-ui-dist/**` (unless packaging is explicitly needed later)
- `target/**`, `.idea/**`, generated build artifacts
- Existing security redaction behavior in `logback-spring.xml` except if required by explicit
  PRD/TECH gap

### New dependencies or packages required

- `org.mongodb:mongodb-driver-sync` (engine support/tests)
- `org.testcontainers:mongodb` (integration/contract tests)
- `org.testfx:testfx-junit5` (+ headless support such as Monocle if CI needs it)
- Potentially `org.liquibase.ext:liquibase-mongodb` test scope for adapter contract tests (runtime
  extension remains external per PRD)

## Implementation steps

- [x] Task 1: Extend domain and descriptor model for MongoDB capability-aware connections
    - What: Add MongoDB engine type and endpoint/bundle modeling so JDBC and Mongo forms/flows are
      represented honestly (no forced JDBC host/port for Mongo).
    - Files: `core/domain/project/*` (`EngineType`, `ConnectionEndpoint`, `DatabaseConnection`),
      `store/project/ProjectDescriptorRepository.java`, related tests.
    - Verify: Core/store unit tests confirm relational descriptors still round-trip and Mongo
      descriptors parse/validate correctly.

- [x] Task 2: Implement MongoDB runtime adapter and extension compatibility checks
    - What: Add Mongo engine adapter and artifact-bundle compatibility validation at load time with
      explicit `EXTENSION_INCOMPATIBLE` style error.
    - Files: `engine/mongodb/*`, `engine/artifact/FileSystemArtifactRegistry.java`,
      `core/error/ErrorCode.java`, engine tests.
    - Verify: Adapter contract tests and Testcontainers MongoDB tests pass for supported bundle
      combinations and fail clearly for mismatches.

- [x] Task 3: Add rollback and lock services in core, planner, and execution/audit flow
    - What: Introduce rollback-by-tag/count/date planning/execution rules, lock inspection/release
      rules, and audit operation typing.
    - Files: `core/service/RollbackService.java`, `core/service/LockService.java`,
      `core/service/OperationPlanner.java`, `core/service/ExecutionService.java`,
      `core/domain/operation/OperationType.java`, tests.
    - Verify: Unit tests prove preview-required, unsupported/missing rollback blocking, explicit
      lock release auditing, and protected confirmation behavior.

- [x] Task 4: Refactor shell/navigation and shared chrome to match mockup IA
    - What: Replace current left nav with grouped sidebar and shared header/project/vault
      components; support per-destination view loading.
    - Files: `app/navigation/NavigationShell.java`, new shared component classes, `app.css`,
      `messages_en.properties`.
    - Verify: UI tests assert nav group structure, active styling, header logical DB selector, badge
      placeholders, and vault footer state.

- [x] Task 5: Implement Overview screen (mockup 1)
    - What: Build cards + matrix + legend + drill-down, using existing matrix/overview services and
      non-blocking refresh.
    - Files: `overview-view.fxml`, `OverviewController.java`, `ProjectStateViewModel.java`,
      `core/service/OverviewService.java` (if needed).
    - Verify: UI tests assert all table/chip states and cell detail drill-down; refresh work is off
      FX thread.

- [x] Task 6: Implement Changelogs screen (mockup 2)
    - What: Build dual DDL/DML cards with numbered entries, rollback labels, and context labels.
    - Files: `changelogs-view.fxml`, `ChangelogsController.java`, changelog viewmodel bindings.
    - Verify: UI tests assert both cards, rollback badge states, and metadata fields.

- [x] Task 7: Implement Promote DDL screen (mockup 3)
    - What: Render target pills, protected banner, promotable prefix, gate list, drift actions, and
      preview-gated execute state.
    - Files: `promote-ddl-view.fxml`, `PromoteDdlController.java`, `ProjectStateViewModel.java`,
      reuse `PromotionGateService`.
    - Verify: Tests assert execute disabled before preview and proper gate-state rendering/order.

- [x] Task 8: Implement Data fixes screen (mockup 4)
    - What: Render ungated DML selection list, row state transitions, protected banner, and
      preview-gated run.
    - Files: `data-fixes-view.fxml`, `DataFixesController.java`, DML operation wiring.
    - Verify: Tests assert no promotion gate dependency and correct preview/run enablement.

- [x] Task 9: Implement Rollback screen UI and operation wiring (mockup 5)
    - What: Add rollback method pills/input, in-scope/untouched markers, per-row rollback
      snippet/warning, Mongo honesty footer.
    - Files: `rollback-view.fxml`, `RollbackController.java`, rollback service bindings.
    - Verify: Tests assert preview mandatory, no-rollback rows visible before execute, unsupported
      Mongo rollback clearly blocked.

- [x] Task 10: Implement Connections master-detail with JDBC/Mongo variants (mockup 6)
    - What: Build connection list + status tags + engine-switched detail forms + test connection and
      storage notes.
    - Files: `connections-view.fxml`, `ConnectionsViewController.java`, connection testing
      integration.
    - Verify: Tests assert form swapping by engine, status badge mapping, and successful
      test-connection flow.

- [x] Task 11: Implement Locks screen and release flow (mockup 7)
    - What: Show lock summary/table/badges and explicit release confirmation (typed name on
      protected env), using Liquibase APIs only.
    - Files: `locks-view.fxml`, `LocksController.java`, lock service integration, audit wiring.
    - Verify: Tests assert lock metadata display, confirmation requirement, and unlocked-state
      recheck after release.

- [x] Task 12: Implement Drivers and extensions screen behavior (mockup 8)
    - What: Add directory paths/rescan, loaded/skipped inventory table, and `DRIVER_MISSING` banner
      with copyable coordinates.
    - Files: `drivers-view.fxml`, `DriverInventoryController.java`, artifact registry presentation
      mapping.
    - Verify: Tests assert table columns/statuses and banner contents for missing Mongo bundle
      members.

- [x] Task 13: Implement Audit log compact layout and export actions (mockup 9)
    - What: Replace wide table with compact row summary + detail access while preserving all FR-13
      fields and export actions.
    - Files: `audit-log-view.fxml`, `AuditLogController.java`, `ProjectStateViewModel.java`, audit
      mapping tests.
    - Verify: Tests assert PREVIEW/SUCCESS/FAILED outcome pills and non-empty CSV/JSON exports with
      required fields.

- [x] Task 14: Add First launch nav stub and secondary-flow placement
    - What: Add setup nav destination for First launch stub; keep vault unlock and environment-rank
      editing as secondary flows.
    - Files: `first-launch-stub-view.fxml`, `FirstLaunchController.java`, `NavigationShell.java`,
      related i18n keys.
    - Verify: UI tests assert selectable nav item and v4 pointer copy.

- [x] Task 15: Full accessibility/performance/regression validation
    - What: Finalize icon+label state chips, keyboard nav checks, mockup fidelity pass, and
      regression tests across core/engine/store/app.
    - Files: app/core/engine/store test suites, `messages_en.properties`, `app.css` touch-ups.
    - Verify: Module test suites pass and manual mockup walkthrough confirms screens 1–9 + stub
      alignment.

## Edge cases and risks

- MongoDB endpoint modeling can regress JDBC assumptions if endpoint types are not clearly
  separated.  
  Handling: explicit engine-aware endpoint model and strict validation in descriptor mapping.
- Extension compatibility may fail late without deterministic metadata source.  
  Handling: enforce compatibility at scan/load and surface actionable error details in Drivers
  screen.
- Rollback “partial support” for Mongo can create misleading UX.  
  Handling: capability-driven UI + preflight checks + explicit no-rollback row warnings + honesty
  footer.
- Lock release safety can be bypassed if direct table updates are used.  
  Handling: only Liquibase lock APIs, post-release re-read verification, and mandatory audit event.
- Large Overview matrix may freeze UI if built on FX thread.  
  Handling: background loading with observable updates and virtualized table usage.
- Replacing primary nav can orphan old views/routes unexpectedly.  
  Handling: map all old destinations to new structure and deprecate stubs only after replacement is
  wired.

## Test plan

- [ ] AC1: Left sidebar shows product name and version (`liquibase-ui 0.1.0`), subtitle ("Unofficial
  community UI"), project card (name, path, branch badge slot, uncommitted badge slot), sectioned
  navigation, and vault footer (`Vault unlocked` / locked state with status dot).
    - Tested in: Task 4, Task 15
    - How: TestFX shell assertions for sidebar sections, labels, project card fields, and vault
      footer state binding.

- [ ] AC2: Navigation groups and items match the mockups: - **Workspace:** Overview, Changelogs - *
  *Operations:** Promote DDL, Data fixes, Rollback - **Environment:** Connections, Locks - **Setup:
  ** Drivers, Audit log, First launch
    - Tested in: Task 4, Task 15
    - How: TestFX nav tree assertions for exact grouped item ordering.

- [ ] AC3: Main content area header shows page title, subtitle (where mockup shows one), and *
  *Logical database** pill selector on the right.
    - Tested in: Task 4
    - How: UI tests assert header presence and logical DB selector binding on each destination.

- [ ] AC4: Active nav item uses light-blue highlight with left accent bar (mockup pattern).
    - Tested in: Task 4, Task 15
    - How: CSS class assertions and visual check against mockup for active destination.

- [ ] AC5: Nav badges: Promote DDL shows promotable count (blue); Connections, Locks, and Drivers
  show problem counts (orange) when applicable.
    - Tested in: Task 4, Task 15
    - How: ViewModel-driven badge count tests + UI color/class verification.

- [ ] AC6: Vault unlock/lock is a dialog or secondary action — not a primary sidebar destination.
    - Tested in: Task 14
    - How: Navigation tests confirm no primary vault nav item and dialog/secondary trigger exists.

- [ ] AC7: Environment rank and `protected` flag editing is a secondary flow (e.g. from Connections
  or project settings), not a primary sidebar item.
    - Tested in: Task 14
    - How: UI tests confirm access via secondary action and no standalone primary nav destination.

- [ ] AC8: Breadcrumb or lineage hint (e.g. `orders > dev → staging → production`).
    - Tested in: Task 5
    - How: Overview UI test checks breadcrumb rendering for selected logical DB.

- [ ] AC9: Rank-ordered environment summary cards: name, rank, JDBC/Mongo URL,
  `N of M changesets deployed` with progress bar, last deployment timestamp, `Protected` tag when
  applicable.
    - Tested in: Task 5
    - How: Controller/viewmodel tests validate card ordering and field completeness.

- [ ] AC10: `DDL changesets by environment` table: columns Changeset, Rollback, one column per
  environment.
    - Tested in: Task 5
    - How: Table column contract test verifies fixed and dynamic environment columns.

- [ ] AC11: Per-cell status chips: `Deployed`, `Pending`, `Not deployed`, `Failed`,
  `Checksum drift`, `Blocked by gate` — each with icon + label + color.
    - Tested in: Task 5, Task 15
    - How: StatusChip tests assert icon+label text and style class per state.

- [ ] AC12: Rollback column shows `defined` or `none defined` (red when absent).
    - Tested in: Task 5
    - How: Overview row rendering tests cover both rollback states and warning style.

- [ ] AC13: Legend row below the table matching mockup states.
    - Tested in: Task 5
    - How: UI test verifies legend entries and labels equal supported matrix states.

- [ ] AC14: `Refresh status` action; refresh does not block the UI thread.
    - Tested in: Task 5, Task 15
    - How: Concurrency test ensures refresh runs off FX thread and UI remains interactive.

- [ ] AC15: Cell click shows underlying `DATABASECHANGELOG` row (FR-11).
    - Tested in: Task 5
    - How: Click interaction test verifies detail panel content includes changelog row evidence.

- [ ] AC16: Two side-by-side cards: `ddl/` (Promotion-gated badge) and `dml/` (Free-running badge).
    - Tested in: Task 6
    - How: Changelogs UI test validates both cards and badge copy.

- [ ] AC17: Subtitle under each card describing tracking table and include order.
    - Tested in: Task 6
    - How: UI text assertions for subtitle content under DDL and DML cards.

- [ ] AC18: Numbered changeset list with id, author, file path, checksum metadata.
    - Tested in: Task 6
    - How: List row rendering tests assert numbered order and metadata fields.

- [ ] AC19: Right-side labels: `rollback defined` / `no rollback` (red) for DDL; `contexts: …` for
  DML.
    - Tested in: Task 6
    - How: Dual-branch rendering tests for rollback and context label variants.

- [ ] AC20: Target environment pill selector; gate source line (e.g.
  `Gate source: orders@staging (rank 2)`).
    - Tested in: Task 7
    - How: Promote screen tests assert selected target pill and computed gate source line.

- [ ] AC21: Protected-environment red banner when target is protected.
    - Tested in: Task 7
    - How: Protected toggle test asserts banner visibility and copy.

- [ ] AC22: PROMOTABLE PREFIX summary card: count, description, contiguous-prefix explanation.
    - Tested in: Task 7
    - How: PromotionGate-driven UI tests verify summary content against gate result.

- [ ] AC23: `Preview SQL (update-sql)` enabled; `Promote N changeset(s)` disabled until preview
  opened (with helper text).
    - Tested in: Task 7
    - How: Button-state tests enforce preview-first execution gating.

- [ ] AC24: Gate evaluation list in changelog order with status badges: `Already there`,
  `Promotable`, `Checksum drift` (with View diff / Override actions), `Blocked by gate`.
    - Tested in: Task 7
    - How: Ordered list rendering tests with fixture statuses and action visibility assertions.

- [ ] AC25: All v2 gate, preview, override, and protected-environment rules remain enforced (FR-08).
    - Tested in: Task 7, Task 15
    - How: Regression tests for `PromotionGateService` + execute guard behavior.

- [ ] AC26: Target connection pills (`logicalDb@env`); note that no promotion state is consulted.
    - Tested in: Task 8
    - How: Data-fixes selection tests confirm list source is connections, not gate state.

- [ ] AC27: Protected-environment banner for protected targets.
    - Tested in: Task 8
    - How: Protected connection fixture test asserts warning banner visibility.

- [ ] AC28: Checkbox list of free-running DML changesets with Idle / Selected row states.
    - Tested in: Task 8
    - How: Row-state tests verify idle/selected style transitions per checkbox toggles.

- [ ] AC29: `Preview SQL` enabled; `Run N changeset(s)` disabled until preview opened.
    - Tested in: Task 8
    - How: Action enablement tests assert preview-gated run state and label count updates.

- [ ] AC30: All v2 DML rules remain enforced (FR-09).
    - Tested in: Task 8, Task 15
    - How: DML planner/execution regression tests from v2 flows.

- [ ] AC31: Target connection pills; rollback method pills (By count / By tag / By date) + value
  input.
    - Tested in: Task 9
    - How: Rollback screen control test verifies method selectors and value input behavior.

- [ ] AC32: Applied changesets list, newest first, with scope summary line.
    - Tested in: Task 9
    - How: Rollback list ordering test asserts descending execution timestamp and scope summary.

- [ ] AC33: Per-row rollback SQL snippet or red "No rollback block defined" message.
    - Tested in: Task 9
    - How: Mixed rollback-available/unavailable fixtures assert row rendering variants.

- [ ] AC34: Row badges: `In scope` / `Untouched`.
    - Tested in: Task 9
    - How: Scope-calculation tests verify badge assignment for selected rollback target.

- [ ] AC35: `Preview rollback SQL` enabled; `Rollback` disabled until preview opened.
    - Tested in: Task 3, Task 9
    - How: Planner+UI tests enforce preview-required rollback execution.

- [ ] AC36: MongoDB honesty footer: narrower rollback coverage stated explicitly.
    - Tested in: Task 9
    - How: Engine-type rendering test asserts footer presence/copy for MongoDB targets.

- [ ] AC37: Master-detail layout: connection list left, detail form right.
    - Tested in: Task 10
    - How: Connections view structural test validates split layout and selection binding.

- [ ] AC38: List shows connection name, engine badge, status tag (`OK`, `AUTHENTICATION_FAILED`,
  `DRIVER_MISSING`).
    - Tested in: Task 10
    - How: Row rendering tests with mocked `ConnectionTestResult` states.

- [ ] AC39: JDBC detail form: Host, Port, Database, Username, Password (vault), Driver, URL
  override.
    - Tested in: Task 10
    - How: JDBC-form visibility tests assert required fields and bindings.

- [ ] AC40: MongoDB detail form: connection string, database, credentials, extension bundle
  reference (no JDBC host/port grid).
    - Tested in: Task 1, Task 10
    - How: Engine-switched form tests assert Mongo fields and JDBC grid absence.

- [ ] AC41: `Test connection` button; footer note about YAML vs vault secret storage.
    - Tested in: Task 10
    - How: Button action test checks tester invocation and footer copy presence.

- [ ] AC42: Secondary entry point for environment rank / protected flag management.
    - Tested in: Task 14
    - How: UI navigation test confirms entry from connections/settings secondary actions.

- [ ] AC43: Summary line when locks present (e.g. "1 connection is locked…").
    - Tested in: Task 11
    - How: Lock summary binding test with mixed locked/unlocked dataset.

- [ ] AC44: Table: Connection, LOCKED, LOCKEDBY, LOCKGRANTED, Held, Action.
    - Tested in: Task 11
    - How: Lock table column contract test against required schema.

- [ ] AC45: Status badges: `✓ Free` (green) / `✗ LOCKED` (red).
    - Tested in: Task 11
    - How: Badge style/text test for both lock states.

- [ ] AC46: `Release lock...` action with explicit confirmation; typed connection name on protected
  environments.
    - Tested in: Task 3, Task 11
    - How: Confirmation-flow tests for normal/protected environments.

- [ ] AC47: Paths to `~/.liquibase-ui/drivers` and `~/.liquibase-ui/extensions`;
  `Rescan directories` action.
    - Tested in: Task 12
    - How: UI tests assert path labels and rescan action triggering registry scan.

- [ ] AC48: Note: drivers never downloaded or bundled; isolated classloaders.
    - Tested in: Task 12
    - How: Static copy assertion + unit test for isolated loader type usage.

- [ ] AC49: `DRIVER_MISSING` alert banner with copyable Maven coordinates (MongoDB bundle example
  included).
    - Tested in: Task 2, Task 12
    - How: Missing-bundle fixture test asserts banner and copy action content.

- [ ] AC50: Inventory table: Artifact, Version, Detected class, Classloader, Status (`✓ Loaded` /
  `⊘ Skipped`).
    - Tested in: Task 12
    - How: Table mapping tests assert all required columns and status rendering.

- [ ] AC51: Subtitle: append-only, local storage path, secrets excluded.
    - Tested in: Task 13
    - How: Audit header text test verifies append-only/local-path/secrets-excluded copy.

- [ ] AC52: Compact row layout: timestamp, operation type, summary, outcome pill (`SUCCESS`,
  `FAILED`, `PREVIEW`).
    - Tested in: Task 13
    - How: Row renderer tests cover all three outcome pill states.

- [ ] AC53: `Export CSV` and `Export JSON` actions.
    - Tested in: Task 13
    - How: Controller export action tests validate both handlers and non-empty payload.

- [ ] AC54: All FR-13 fields available on expand or detail view.
    - Tested in: Task 13
    - How: Detail expansion tests assert full `AuditEvent` field availability.

- [ ] AC55: Nav item "First launch" exists and is selectable.
    - Tested in: Task 14
    - How: Setup nav tests verify presence and route activation.

- [ ] AC56: Page shows title and short pointer that the full three-step onboarding ships
  in [v4](../v4/).
    - Tested in: Task 14
    - How: First-launch view copy assertion for v4 pointer message.

- [ ] AC57: v4 replaces this stub with mockup 10 content (FR-15 extension).
    - Tested in: Task 14
    - How: Stub-marking test/documentation note confirms placeholder intent and replacement
      boundary.

- [ ] AC58: Rollback SQL preview is mandatory before execution
    - Tested in: Task 3, Task 9
    - How: Service and UI guard tests assert rollback execution rejects without preview
      confirmation.

- [ ] AC59: Changesets without a rollback block are identified before the operation starts
    - Tested in: Task 3, Task 9
    - How: Rollback planning tests assert pre-execution detection and surfaced warning state.

- [ ] AC60: For MongoDB, unsupported rollback is stated explicitly rather than attempted
    - Tested in: Task 2, Task 3, Task 9
    - How: Mongo capability tests assert explicit unsupported status and no execute invocation.

- [ ] AC61: MongoDB: connection string, database, credentials, extension reference
    - Tested in: Task 1, Task 2, Task 10
    - How: Descriptor/domain mapping tests + connection UI form tests validate all required fields.

- [ ] AC62: Lock holder and lock time are displayed before any release action
    - Tested in: Task 11
    - How: Lock detail rendering tests assert holder/grant time visible on locked rows.

- [ ] AC63: Releasing requires explicit confirmation
    - Tested in: Task 11
    - How: Release action tests verify confirm step is mandatory.

- [ ] AC64: The action is written to the audit log
    - Tested in: Task 3, Task 11, Task 13
    - How: Integration test asserts `LOCK_RELEASED` event appears in audit repository and UI.

- [ ] AC65: Preview available for rollback (DML preview shipped in v2)
    - Tested in: Task 3, Task 9
    - How: Rollback planner/preview tests verify rollback SQL preview generation path.

## Open questions

- Should old stub views (`project-overview.fxml`, `status-history-view.fxml`,
  `preview-execute-view.fxml`) be removed in M3, or kept as temporary internal aliases until v4?
- For MongoDB compatibility checks, should extension JAR manifest metadata be trusted, or should an
  explicit supported-version map be maintained in code/config?
- For rollback on mixed capability sets, should the UI hard-block immediately on first unsupported
  changeset, or allow preview with explicit non-executable rows and final block on execute?
- Should TestFX be introduced now for automated mockup/shell verification, or should UI verification
  remain manual for M3 with unit/controller tests only?
