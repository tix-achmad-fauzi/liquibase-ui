# Product Requirements Document — liquibase-ui (v3 / M3)

| Field              | Value                                               |
|--------------------|-----------------------------------------------------|
| **Version**        | docs/v3 — M3 MongoDB, rollback, locks, mockup UI    |
| **Builds on**      | [docs/v2](../v2/) — M2                              |
| **Last updated**   | 2026-08-30                                          |
| **Technical spec** | [TECH.md](./TECH.md)                                |
| **Visual spec**    | [docs/mockups/](../mockups/) (canonical desktop UI) |

### Scope (this version)

1. **Mockup-aligned desktop UI** — retrofit the v1/v2 skeleton onto the workbench defined in
   `docs/mockups/` (screens 1–9 plus a First launch nav stub).
2. **MongoDB** via `liquibase-mongodb`, rollback by tag/count/date, lock inspection and release.

### Inherited constraints

All [v1](../v1/PRD.md) and [v2](../v2/PRD.md) constraints, plus:

- MongoDB-specific honesty about rollback limitations and extension/Liquibase version pairing.
- **Visual contract:** every screen MUST follow the corresponding mockup PNG in `docs/mockups/`.
  State is never communicated by color alone (icon + label + color).
- The mockup sidebar is the primary navigation model. Screens that existed in v1/v2 but are absent
  from the mockups (generic Preview, Status/History, standalone Environments list) are secondary
  flows, not primary nav items.

### Mockup index

| Mockup                                              | Screen                                | Primary FR      |
|-----------------------------------------------------|---------------------------------------|-----------------|
| [1.overview.png](../mockups/1.overview.png)         | Environment overview                  | FR-UI-02, FR-11 |
| [2.changelogs.png](../mockups/2.changelogs.png)     | Changelogs                            | FR-05           |
| [3.promote-ddl.png](../mockups/3.promote-ddl.png)   | Promote DDL                           | FR-08           |
| [4.data-fixes.png](../mockups/4.data-fixes.png)     | Data fixes (DML)                      | FR-09           |
| [5.rollback.png](../mockups/5.rollback.png)         | Rollback                              | FR-10           |
| [6.connections.png](../mockups/6.connections.png)   | Connections                           | FR-03           |
| [7.locks.png](../mockups/7.locks.png)               | Locks                                 | FR-14           |
| [8.drivers.png](../mockups/8.drivers.png)           | Drivers and extensions                | FR-04           |
| [9.auditlog.png](../mockups/9.auditlog.png)         | Audit log                             | FR-13           |
| [10.firstlaunch.png](../mockups/10.firstlaunch.png) | First launch (stub in v3; full in v4) | FR-UI-03        |

---

## 1. Database Support — MongoDB

| Engine      | Liquibase support             | Driver / connector                    | Notes                |
|-------------|-------------------------------|---------------------------------------|----------------------|
| **MongoDB** | `liquibase-mongodb` extension | `mongodb-driver-sync` + extension JAR | **Not JDBC.** See §2 |

Relational engines remain as specified in [v1](../v1/PRD.md).

---

## 2. MongoDB design constraints

MongoDB support in Liquibase comes from the `liquibase-mongodb` extension, which uses the MongoDB
Java driver and a `mongodb://` connection string rather than a JDBC URL. Consequences:

- The connection form for MongoDB differs from the JDBC form; do not force a shared "JDBC URL"
  field (see mockup 6: `billing@production` uses MongoDB, not host/port grid).
- The DDL/DML distinction maps to different change types: DDL ≈ `createCollection`, `createIndex`,
  `dropIndex`; DML ≈ `insertMany`, `runCommand`, `insertOne`.
- Rollback coverage is narrower than for relational engines. The UI must show, per changeset,
  whether a rollback is defined, and must not imply rollback is available when it is not (mockup 5
  footer).
- The extension JAR version must match the Liquibase core version. The tool must validate this
  pairing at load time and report a clear error rather than failing at execution time (mockup 8
  `DRIVER_MISSING` alert for MongoDB bundle).

---

## 3. User Stories

**UI**

- As a release engineer, I want the same sidebar and page layout on every screen so that I always
  know where I am and how to reach Promote DDL, Connections, or Audit log.
- As a DBA, I want the environment overview to show cards and a changeset matrix in one view so that
  I can answer "where has this changeset landed?" without switching screens.

**Operations**

- As a user with a `DATABASECHANGELOGLOCK` left locked by a crashed run, I want a guided way to
  inspect and release the lock so that I am not blocked indefinitely.

Rollback and MongoDB promotion stories extend v2 promotion flows to MongoDB logical databases.

---

## 4. Functional Requirements

### FR-UI-01 — Application shell

The desktop workbench MUST match the mockup shell on every screen.

- [ ] Left sidebar shows product name and version (`liquibase-ui 0.1.0`), subtitle ("Unofficial
  community UI"), project card (name, path, branch badge slot, uncommitted badge slot), sectioned
  navigation, and vault footer (`Vault unlocked` / locked state with status dot).
- [ ] Navigation groups and items match the mockups:
    - **Workspace:** Overview, Changelogs
    - **Operations:** Promote DDL, Data fixes, Rollback
    - **Environment:** Connections, Locks
    - **Setup:** Drivers, Audit log, First launch
- [ ] Main content area header shows page title, subtitle (where mockup shows one), and **Logical
  database** pill selector on the right.
- [ ] Active nav item uses light-blue highlight with left accent bar (mockup pattern).
- [ ] Nav badges: Promote DDL shows promotable count (blue); Connections, Locks, and Drivers show
  problem counts (orange) when applicable.
- [ ] Vault unlock/lock is a dialog or secondary action — not a primary sidebar destination.
- [ ] Environment rank and `protected` flag editing is a secondary flow (e.g. from Connections or
  project settings), not a primary sidebar item.

### FR-UI-02 — Screen map (mockups 1–9)

Each screen MUST implement the layout and copy shown in its mockup PNG.

#### Overview ([1.overview.png](../mockups/1.overview.png))

- [ ] Breadcrumb or lineage hint (e.g. `orders > dev → staging → production`).
- [ ] Rank-ordered environment summary cards: name, rank, JDBC/Mongo URL, `N of M changesets
  deployed` with progress bar, last deployment timestamp, `Protected` tag when applicable.
- [ ] `DDL changesets by environment` table: columns Changeset, Rollback, one column per
  environment.
- [ ] Per-cell status chips: `Deployed`, `Pending`, `Not deployed`, `Failed`, `Checksum drift`,
  `Blocked by gate` — each with icon + label + color.
- [ ] Rollback column shows `defined` or `none defined` (red when absent).
- [ ] Legend row below the table matching mockup states.
- [ ] `Refresh status` action; refresh does not block the UI thread.
- [ ] Cell click shows underlying `DATABASECHANGELOG` row (FR-11).

#### Changelogs ([2.changelogs.png](../mockups/2.changelogs.png))

- [ ] Two side-by-side cards: `ddl/` (Promotion-gated badge) and `dml/` (Free-running badge).
- [ ] Subtitle under each card describing tracking table and include order.
- [ ] Numbered changeset list with id, author, file path, checksum metadata.
- [ ] Right-side labels: `rollback defined` / `no rollback` (red) for DDL; `contexts: …` for DML.

#### Promote DDL ([3.promote-ddl.png](../mockups/3.promote-ddl.png))

- [ ] Target environment pill selector; gate source line (e.g. `Gate source: orders@staging
  (rank 2)`).
- [ ] Protected-environment red banner when target is protected.
- [ ] PROMOTABLE PREFIX summary card: count, description, contiguous-prefix explanation.
- [ ] `Preview SQL (update-sql)` enabled; `Promote N changeset(s)` disabled until preview opened
  (with helper text).
- [ ] Gate evaluation list in changelog order with status badges: `Already there`, `Promotable`,
  `Checksum drift` (with View diff / Override actions), `Blocked by gate`.
- [ ] All v2 gate, preview, override, and protected-environment rules remain enforced (FR-08).

#### Data fixes ([4.data-fixes.png](../mockups/4.data-fixes.png))

- [ ] Target connection pills (`logicalDb@env`); note that no promotion state is consulted.
- [ ] Protected-environment banner for protected targets.
- [ ] Checkbox list of free-running DML changesets with Idle / Selected row states.
- [ ] `Preview SQL` enabled; `Run N changeset(s)` disabled until preview opened.
- [ ] All v2 DML rules remain enforced (FR-09).

#### Rollback ([5.rollback.png](../mockups/5.rollback.png))

- [ ] Target connection pills; rollback method pills (By count / By tag / By date) + value input.
- [ ] Applied changesets list, newest first, with scope summary line.
- [ ] Per-row rollback SQL snippet or red "No rollback block defined" message.
- [ ] Row badges: `In scope` / `Untouched`.
- [ ] `Preview rollback SQL` enabled; `Rollback` disabled until preview opened.
- [ ] MongoDB honesty footer: narrower rollback coverage stated explicitly.

#### Connections ([6.connections.png](../mockups/6.connections.png))

- [ ] Master-detail layout: connection list left, detail form right.
- [ ] List shows connection name, engine badge, status tag (`OK`, `AUTHENTICATION_FAILED`,
  `DRIVER_MISSING`).
- [ ] JDBC detail form: Host, Port, Database, Username, Password (vault), Driver, URL override.
- [ ] MongoDB detail form: connection string, database, credentials, extension bundle reference
  (no JDBC host/port grid).
- [ ] `Test connection` button; footer note about YAML vs vault secret storage.
- [ ] Secondary entry point for environment rank / protected flag management.

#### Locks ([7.locks.png](../mockups/7.locks.png))

- [ ] Summary line when locks present (e.g. "1 connection is locked…").
- [ ] Table: Connection, LOCKED, LOCKEDBY, LOCKGRANTED, Held, Action.
- [ ] Status badges: `✓ Free` (green) / `✗ LOCKED` (red).
- [ ] `Release lock...` action with explicit confirmation; typed connection name on protected
  environments.

#### Drivers ([8.drivers.png](../mockups/8.drivers.png))

- [ ] Paths to `~/.liquibase-ui/drivers` and `~/.liquibase-ui/extensions`; `Rescan directories`
  action.
- [ ] Note: drivers never downloaded or bundled; isolated classloaders.
- [ ] `DRIVER_MISSING` alert banner with copyable Maven coordinates (MongoDB bundle example
  included).
- [ ] Inventory table: Artifact, Version, Detected class, Classloader, Status (`✓ Loaded` /
  `⊘ Skipped`).

#### Audit log ([9.auditlog.png](../mockups/9.auditlog.png))

- [ ] Subtitle: append-only, local storage path, secrets excluded.
- [ ] Compact row layout: timestamp, operation type, summary, outcome pill (`SUCCESS`, `FAILED`,
  `PREVIEW`).
- [ ] `Export CSV` and `Export JSON` actions.
- [ ] All FR-13 fields available on expand or detail view.

### FR-UI-03 — First launch (nav stub)

v3 ships a minimal First launch destination reachable from Setup nav.

- [ ] Nav item "First launch" exists and is selectable.
- [ ] Page shows title and short pointer that the full three-step onboarding ships in [v4](../v4/).
- [ ] v4 replaces this stub with mockup 10 content (FR-15 extension).

---

### FR-10 — Rollback

Roll back by tag, count, or date, using Liquibase OSS rollback. UI per mockup 5.

- [ ] Rollback SQL preview is mandatory before execution
- [ ] Changesets without a rollback block are identified before the operation starts
- [ ] For MongoDB, unsupported rollback is stated explicitly rather than attempted

### FR-03 extension — MongoDB connections

UI per mockup 6 (MongoDB variant).

- [ ] MongoDB: connection string, database, credentials, extension reference

### FR-14 — Lock management

UI per mockup 7.

- [ ] Lock holder and lock time are displayed before any release action
- [ ] Releasing requires explicit confirmation
- [ ] The action is written to the audit log

### FR-07 extension

- [ ] Preview available for rollback (DML preview shipped in v2)

---

## 5. Non-Functional Requirements

| Area                | Requirement                                                                                                  |
|---------------------|--------------------------------------------------------------------------------------------------------------|
| **Visual fidelity** | Layout, grouping, badges, pills, and status chips match mockups within reasonable JavaFX rendering tolerance |
| **Accessibility**   | Icon + label + color for every state chip and badge; keyboard navigation through sidebar and primary actions |
| **Reliability**     | Lock release via Liquibase APIs only — never direct lock table writes                                        |
| **Safety**          | Rollback SQL preview mandatory before execution                                                              |
| **Responsiveness**  | Overview matrix and gate lists use virtualized or batched rendering; no FX-thread blocking                   |

---

## 6. Risks

| Risk                                                                        | Impact | Mitigation                                                                             |
|-----------------------------------------------------------------------------|--------|----------------------------------------------------------------------------------------|
| MongoDB's non-JDBC, partially-supported model leaks into the UI abstraction | Medium | Model engine abstraction around MongoDB constraints from the start; honest rollback UI |
| UI retrofit scope delays M3 backend work                                    | Medium | Shell and shared components first; screen tasks ordered by dependency in PLAN.md       |
| Mockup PNGs drift from implementation                                       | Low    | Mockups are visual contract; update mockups or docs together when layout changes       |

---

## 7. Timeline and Exit Criteria

**M3 — Mockup UI, MongoDB, rollback, locks (4 weeks)**

FR-UI-01, FR-UI-02, FR-UI-03 (stub), FR-10, FR-03 MongoDB, FR-14.

*Exit criteria: all nine mockup screens (1–9) are navigable and match the visual contract; MongoDB
logical database is promotable through the same pipeline; rollback limitations shown honestly; lock
release audited.*

Implementation tasks: [PLAN.md](./PLAN.md).
