# Technical Specification — liquibase-ui (v3 / M3)

| Field       | Value                                            |
|-------------|--------------------------------------------------|
| Version     | docs/v3 — M3 MongoDB, rollback, locks, mockup UI |
| Builds on   | [docs/v2/TECH.md](../v2/TECH.md)                 |
| Source PRD  | [PRD.md](./PRD.md)                               |
| Visual spec | [docs/mockups/](../mockups/)                     |

### Scope

1. **Mockup shell and nine primary screens** — replace v1/v2 placeholder navigation and stub FXML.
2. MongoDB extension bundles, `MongoDbEngineAdapter`, rollback planning/execution, lock management.

### Inherited constraints

All prior TECH versions; promotion and audit contracts from v2 apply to MongoDB operations. UI MUST
follow mockup PNGs in `docs/mockups/`.

---

## 1. Mockup shell architecture

### 1.1 Layout

Replace the current five-button [
`NavigationShell`](../../liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/NavigationShell.java)
with a mockup-aligned workbench:

```text
BorderPane (root)
├── left: SidebarVBox
│   ├── brand (title + subtitle)
│   ├── projectCard (name, path, git badge slots)
│   ├── nav groups (Workspace / Operations / Environment / Setup)
│   └── vaultFooter (status dot + label)
└── center: ContentStack
    ├── pageHeader (title, subtitle, logicalDbPill)
    └── pageBody (FXML-loaded per destination)
```

FXML per destination under `liquibase-ui-app/src/main/resources/fxml/`. Controllers remain Spring
beans; `FXMLLoader` uses `ApplicationContext::getBean`.

### 1.2 Navigation destinations

| Nav item     | FXML (proposed)               | Controller                  | Replaces / merges                                         |
|--------------|-------------------------------|-----------------------------|-----------------------------------------------------------|
| Overview     | `overview-view.fxml`          | `OverviewController`        | `project-overview`, `cross-environment-matrix`, env cards |
| Changelogs   | `changelogs-view.fxml`        | `ChangelogsController`      | `changelog-browser-view`                                  |
| Promote DDL  | `promote-ddl-view.fxml`       | `PromoteDdlController`      | part of `preview-execute-view`                            |
| Data fixes   | `data-fixes-view.fxml`        | `DataFixesController`       | part of `preview-execute-view`                            |
| Rollback     | `rollback-view.fxml`          | `RollbackController`        | new                                                       |
| Connections  | `connections-view.fxml`       | `ConnectionsViewController` | expand existing                                           |
| Locks        | `locks-view.fxml`             | `LocksController`           | new                                                       |
| Drivers      | `drivers-view.fxml`           | `DriverInventoryController` | expand existing                                           |
| Audit log    | `audit-log-view.fxml`         | `AuditLogController`        | compact layout                                            |
| First launch | `first-launch-stub-view.fxml` | `FirstLaunchController`     | v4 replaces with full view                                |

Secondary (not in sidebar): vault unlock dialog, environment rank editor dialog, SQL preview panel
(dialog or slide-over — not a nav destination).

Deprecate or repurpose: generic `preview-execute-view.fxml`, standalone
`environment-management-view`
as primary nav, `status-history-view` as primary nav.

### 1.3 Design tokens (`app.css`)

Centralize mockup styling as CSS classes and variables:

| Token            | Mockup value                              | Usage                                |
|------------------|-------------------------------------------|--------------------------------------|
| Page background  | `#F9FAFB`                                 | `.app-root`, content area            |
| Card surface     | white, 8–12px radius, light border        | environment cards, ddl/dml panels    |
| Active nav       | light blue bg + 3px left accent           | `.nav-item-active`                   |
| Primary pill     | solid blue selected, white unselected     | env/connection selectors             |
| Status chips     | green/blue/red/orange/gray + icon + label | matrix cells, gate rows, audit pills |
| Protected banner | light red bg, warning icon                | promote/data-fixes targets           |
| Badge blue       | promotable count                          | Promote DDL nav                      |
| Badge orange     | problem count                             | Connections, Locks, Drivers nav      |
| Typography       | sans-serif hierarchy                      | title 18px bold, subtitle 13px muted |

Follow [javafx-theming-icons-styling](../../.cursor/skills/javafx-theming-icons-styling/SKILL.md)
and [javafx-ui-layout-navigation](../../.cursor/skills/javafx-ui-layout-navigation/SKILL.md).

### 1.4 Shared chrome components

Extract reusable JavaFX controls (FXML fragments or small components):

- `SidebarProjectCard` — name, path, branch badge, uncommitted badge (slots empty until v5 FR-16).
- `PageHeader` — title, subtitle, logical database `ComboBox` styled as pill.
- `StatusChip` — icon + text + style class for each `ChangesetState`.
- `ProtectedEnvironmentBanner` — bound to `ProjectStateViewModel.protectedEnvironmentProperty()`.
- `PreviewGateActions` — Preview enabled / Execute disabled until preview-open flag set.
- `NavBadge` — circular count on nav items.

### 1.5 ViewModel bindings

Extend [
`ProjectStateViewModel`](../../liquibase-ui-app/src/main/java/io/github/liquibaseui/app/viewmodel/ProjectStateViewModel.java):

- `selectedLogicalDatabase`, `logicalDatabases` for header pill.
- `promotableCount`, `connectionProblemCount`, `lockProblemCount`, `driverProblemCount` for nav
  badges.
- `vaultUnlocked` for footer dot/label.
- Reuse existing matrix, audit, and gate state from v2 services.

All DB/Liquibase work off FX thread; bind results on `Platform.runLater` or observable wrappers.

---

## 2. Screen implementation notes

### 2.1 Overview

Merge [
`OverviewService`](../../liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/OverviewService.java)
snapshot with environment metadata:

- Top: environment cards from project descriptor + per-env deployment stats.
- Bottom: virtualized `TableView` or `GridPane` for changeset × environment matrix (reuse
  [
  `CrossEnvironmentMatrixController`](../../liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/CrossEnvironmentMatrixController.java)
  logic).
- Legend row as static `HBox` of `StatusChip` samples.
- Cell click → detail pane with `DATABASECHANGELOG` row JSON/text.

### 2.2 Changelogs

Replace `TreeView` with two `VBox` cards. Populate from changelog parse pipeline (FR-05). DML card
only visible when `dml/` root configured.

### 2.3 Promote DDL / Data fixes / Rollback

Split [
`preview-execute-view.fxml`](../../liquibase-ui-app/src/main/resources/fxml/preview-execute-view.fxml)
into three operation-specific views. Shared preview panel:

- In-page `TextArea` or modal dialog for generated SQL.
- Copy/save actions.
- Execute button bound to plan fingerprint + preview-open + protected confirmation flags.

Promote DDL wires [
`PromotionGateService`](../../liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/PromotionGateService.java)
evaluation list.

### 2.4 Connections

Master-detail: `ListView<ConnectionRow>` + `GridPane` form. Switch form template by
`EngineCapabilities.supportsJdbc`. MongoDB uses connection-string fields per PRD §1.2 descriptor.

### 2.5 Locks

New `LockService` in core (or extend engine port) wrapping Liquibase lock inspect/release. Table
bound to observable list; `Release lock...` opens confirmation dialog → `ExecutionService` audit
path.

### 2.6 Drivers

Replace `ListView` with `TableView` columns from mockup 8. Missing-artifact banner bound to
connections referencing absent SHA-256 entries. Copy-to-clipboard for Maven coordinates.

### 2.7 Audit log

Replace wide multi-column table with compact custom row cells (timestamp | operation | summary |
outcome pill). Expand row or side panel for full FR-13 fields. Keep CSV/JSON export on
[
`AuditService`](../../liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/AuditService.java).

---

## 3. Extension compatibility (MongoDB)

### 3.1 Artifact bundles

MongoDB requires multiple JARs (extension + driver). Modeled as **artifact bundle**, not single
driver. All bundle members fingerprinted in operation plan.

At load time: extension's declared Liquibase compatibility MUST match pinned core version. Known
incompatibility blocks operation; unknown compatibility → explicit warning.

Drivers screen shows bundle members in `DRIVER_MISSING` alert (mockup 8 MongoDB example).

### 3.2 Descriptor shape

```yaml
engine: "MONGODB"
endpoint:
  connectionString: "mongodb://db.example.invalid:27017"
  database: "orders"
credentialRef: "..."
artifactBundleRef:
  extensionSha256: "..."
  dependencySha256: [ "..." ]
```

---

## 4. MongoDbEngineAdapter

Add to engine capabilities model:

```text
EngineCapabilities
├── supportsJdbc = false
├── supportsRollbackByTag / ByCount / ByDate  (per adapter truth)
├── supportsLockInspection
└── supportedChangeCategories
```

Capability-driven UI — hide unsupported rollback method pills on MongoDB connections; show honesty
footer on Rollback screen.

Connection lifecycle same as relational (§10 v1) with MongoDB endpoint and extension bundle runtime.

Error code `EXTENSION_INCOMPATIBLE` — install matching MongoDB extension version.

---

## 5. Rollback

Supported selectors: tag, count, UTC instant (subject to adapter capabilities).

Planning:

1. Read live deployment history.
2. Resolve exact changesets rollback would affect.
3. Determine rollback capability per changeset.
4. Block if any required rollback undefined or unsupported.
5. Generate rollback SQL; require preview and confirmation.

Execution: Liquibase rollback APIs only. UI per mockup 5.

Add `RollbackService` in core; `RollbackController` binds to planning result list.

Safety matrix row:

| Rollback | Preview Yes | Protected typed confirmation Yes | Gate = capability checks |

---

## 6. Lock management

Lock screen via Liquibase-supported APIs (mockup 7):

- Scope: DDL or DML.
- Connection and table.
- Locked status, grant time, holder, held duration.
- Last operation evidence when locally available.

Release: explicit confirmation; typed connection name on protected environments; audit record
(`LOCK_RELEASED`). Invoke Liquibase release lock; verify unlocked state — **never** update lock row
directly.

Safety matrix row:

| Release lock | Lock details (not SQL) | Protected typed confirmation Yes | Gate No |

---

## 7. Operation types

Extend `OperationType`:

```text
ROLLBACK_TAG | ROLLBACK_COUNT | ROLLBACK_DATE | RELEASE_LOCK
```

---

## 8. i18n and assets

All mockup copy in `messages_en.properties` with keys grouped by screen:

- `shell.*`, `nav.*`, `overview.*`, `changelogs.*`, `promote.*`, `datafixes.*`, `rollback.*`,
  `connections.*`, `locks.*`, `drivers.*`, `audit.*`, `firstlaunch.*`

Icons: prefer Ikonli or inline SVG paths for status chips (check, clock, circle, X, star, lock).

---

## 9. Testing

### 9.1 Contract tests

MongoDB adapter: connect, parse, status, preview, update, rollback capability honesty, lock
inspect/release, extension compatibility check.

Integration: Testcontainers MongoDB versions supported by pinned extension; bundle loaded via
production classloader path.

### 9.2 Desktop tests (TestFX or equivalent)

| Test             | Asserts                                                          |
|------------------|------------------------------------------------------------------|
| Shell navigation | All 10 nav items present in correct groups; selecting loads FXML |
| Overview legend  | All six state chips visible with text labels                     |
| Promote DDL gate | Execute disabled until preview opened                            |
| Data fixes       | Checkbox selection updates Run button label                      |
| Rollback         | Missing rollback row shown in warning style                      |
| Connections      | JDBC vs MongoDB form swap by engine type                         |
| Locks            | Release requires confirmation                                    |
| Drivers          | DRIVER_MISSING banner shows copy buttons                         |
| Audit            | Export buttons produce non-empty output                          |
| Accessibility    | No state-only color assertion without accompanying text node     |

Threat model revisited for MongoDB before M3 exit.

---

## 10. Requirements traceability (v3)

| Requirement      | Sections | Verification               |
|------------------|----------|----------------------------|
| FR-UI-01 Shell   | 1        | Desktop nav + chrome tests |
| FR-UI-02 Screens | 2        | TestFX per mockup screen   |
| FR-UI-03 Stub    | 2.10     | Nav + placeholder content  |
| FR-10 Rollback   | 5        | Capability contract tests  |
| FR-14 Locks      | 6        | Engine integration         |
| FR-03 MongoDB    | 3, 4     | Adapter + extension tests  |

---

## 11. M3 exit criteria

- All mockup screens 1–9 navigable and visually aligned with PNGs.
- v1/v2 placeholder nav and stub FXML removed or deprecated.
- Supported MongoDB operations follow same safety/audit contracts as relational engines.
- Rollback limitations accurately displayed. Lock release audited and verified through Liquibase.

Follow-up ADR: ADR-004 (Liquibase + MongoDB extension compatibility policy).

Implementation tasks: [PLAN.md](./PLAN.md).
