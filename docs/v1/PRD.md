# Product Requirements Document — liquibase-ui

| Field                 | Value                                             |
|-----------------------|---------------------------------------------------|
| **Product**           | liquibase-ui                                      |
| **Type**              | Open source cross-platform desktop application    |
| **Status**            | Draft v0.1 — for review                           |
| **Last updated**      | 2026-08-30                                        |
| **Runtime**           | Java 25 LTS                                       |
| **Application stack** | Spring Boot 4.x, JavaFX 25 LTS, Liquibase OSS 4.x |
| **Proposed license**  | Apache License 2.0                                |

---

## 1. Summary

liquibase-ui is a desktop GUI for [Liquibase Open Source](https://docs.liquibase.com/) that lets
teams manage database migrations across multiple environments and multiple databases from one place.
It enforces a **promotion pipeline for DDL changes** (a schema change must succeed in a lower
environment before it can reach a higher one) while keeping **DML changes free-running** (executable
in any environment without promotion). Database drivers are not bundled — users drop JDBC JAR files
into a local `drivers/` directory, which keeps the tool compatible with arbitrary database versions
and avoids redistributing incompatibly-licensed drivers.

---

## 2. Problem Statement

Liquibase OSS is powerful but CLI-only. Teams running migrations across development, staging, and
production must memorize command flags, hand-manage `liquibase.properties` files per environment,
and keep a mental model of which changesets have landed where. The result is a recurring class of
incidents: a changeset applied straight to production without ever running in staging, a changelog
file edited after deployment causing checksum failures, or a DML script run against the wrong
connection because two `.properties` files looked alike.

The people who feel this are backend developers and release engineers who deploy weekly or more, and
the DBAs who inherit the fallout. The cost of not solving it is measured in production incidents
caused by untested schema changes and in the hours spent reconciling drifted environments by hand.

---

## 3. Goals

| #  | Goal                                                                                                                             | How we know it succeeded                                                                                         |
|----|----------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------|
| G1 | Make the deployment state of every changeset across every environment visible in one screen                                      | A user can answer "is changeset X in production?" in under 10 seconds without opening a SQL client               |
| G2 | Make it structurally impossible to apply a DDL change to a higher environment that has not succeeded in the environment below it | 100% of DDL executions are gated; the gate cannot be bypassed without an explicitly logged override              |
| G3 | Let DML run wherever it is needed without ceremony, while still being previewed and audited                                      | A DML script can be executed against any environment in ≤ 3 clicks, and every execution appears in the audit log |
| G4 | Support new database versions without shipping a new application release                                                         | A user can add support for an untested driver version by copying one JAR file, with no rebuild                   |
| G5 | Reduce time to first successful migration for a new user                                                                         | A new user connects a database and runs their first `update` in under 10 minutes from first launch               |

---

## 4. Non-Goals

| #   | Non-goal                                                                                                                                  | Rationale                                                                                                       |
|-----|-------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------|
| NG1 | Reimplementing Liquibase Pro features (policy/quality checks, targeted rollback of a single changeset, structured logging, observability) | Those are commercial features; liquibase-ui wraps OSS capabilities only                                         |
| NG2 | Server, web, or multi-user hosted mode with accounts and RBAC                                                                             | v1 is a single-user desktop tool. Team coordination happens in Git, which already owns the changelog files      |
| NG3 | Acting as a CI/CD system (scheduling, webhooks, pipeline orchestration)                                                                   | liquibase-ui is a human-operated console; automated deployment belongs in the team's existing CI                |
| NG4 | Visual schema designer, ERD editor, or general-purpose SQL IDE                                                                            | Large adjacent product surface with strong incumbents; adds no value to the migration problem                   |
| NG5 | Oracle, SQL Server, DB2, and other engines beyond the four listed in §8                                                                   | Each engine adds testing burden. The driver architecture is designed so these can be added later without rework |
| NG6 | Authoring changesets with AI or auto-generating migrations from code entities                                                             | Out of scope for the initial phase; may be revisited once the core workflow is stable                           |
| NG7 | Bundling JDBC drivers in the distribution                                                                                                 | Licensing (see §14) and version-compatibility reasons; drivers are user-supplied by design                      |

---

## 5. Target Users

| Persona                       | Description                                                             | Primary need                                                                |
|-------------------------------|-------------------------------------------------------------------------|-----------------------------------------------------------------------------|
| **Backend developer**         | Writes changesets, deploys to dev constantly, rarely touches production | Fast local iteration, clear feedback when a changeset fails                 |
| **Release engineer / DevOps** | Owns the promotion of changes toward production                         | A reliable gate, a dry-run preview, and an audit trail                      |
| **DBA**                       | Reviews and approves what reaches production; owns data integrity       | Generated SQL preview before execution, rollback readiness, drift detection |
| **Tech lead**                 | Accountable for the state of all environments                           | A cross-environment overview and history                                    |

---

## 6. Key Concepts and Domain Model

These terms are used consistently throughout this document and should be used consistently in the
codebase.

```
Workspace
 └── Project                       (maps 1:1 to a Git repository containing changelogs)
      ├── Environment              (ordered: dev → staging → production)
      │    └── DatabaseConnection  (concrete host/port/credentials)
      ├── LogicalDatabase          (e.g. "orders", "billing")
      └── ChangelogSet
           ├── DDL changelog root  (promotion-gated)
           └── DML changelog root  (free-running)
```

- **Project** — a directory on disk containing changelog files, plus a `liquibase-ui.yaml` project
  descriptor. Committed to Git.
- **Environment** — a named tier with an explicit integer **rank** that defines promotion order.
  Environments may be flagged `protected` (extra confirmations, see §12).
- **Logical database** — a database identity that exists in more than one environment. `orders@dev`,
  `orders@staging`, and `orders@production` are three `DatabaseConnection` instances of one
  `LogicalDatabase`. **Promotion happens along a logical database's lineage.**
- **DatabaseConnection** — an engine type, JDBC URL (or MongoDB connection string), driver
  reference, and a credential reference. Non-secret parts are committed; secrets are not (§12).
- **Changeset state** — per changeset, per connection: `NOT_DEPLOYED`, `PENDING`, `DEPLOYED`,
  `FAILED`, `CHECKSUM_DRIFT`, `BLOCKED_BY_GATE`.

---

## 7. Change Management Model

This is the core opinion of the product and the section most likely to be contested during review.

### 7.1 DDL — promotion-gated

**Rule:** a DDL changeset may be applied to environment of rank *N* only if it is recorded as
successfully deployed on the same logical database in the environment of rank *N−1*, and its
checksum there matches the current file.

Mechanics:

1. Changelog files are shared and identical across environments (one Git-tracked source of truth).
   Environments differ only in connection and in what has been applied so far.
2. A successful DDL deployment writes a **Liquibase tag** (`liquibase-ui/<logical-db>/<timestamp>`)
   so promotion to the next environment can run as `update-to-tag`, which is idiomatic Liquibase
   rather than a custom mechanism.
3. Before execution, liquibase-ui computes the **promotable prefix**: the longest contiguous run of
   changesets, from the top of the changelog, that are `DEPLOYED` in the lower environment.
   Changesets after a gap are `BLOCKED_BY_GATE` and reported as "blocked by gap at changeset X".
4. Rank-1 (lowest) environments have no gate — that is where changes enter the pipeline.
5. **Checksum drift** — if a changeset's current `MD5SUM` differs from the one recorded in the lower
   environment, promotion is blocked with a diff view. Editing an already-deployed changeset is the
   single most common cause of migration incidents and must fail loudly.
6. **Override** — a user may force promotion past the gate. This requires a typed reason, is
   recorded in the audit log as `GATE_OVERRIDE`, and is surfaced permanently in the environment
   overview. It is deliberately more effort than doing it correctly.

### 7.2 DML — free-running

**Rule:** DML changesets may be executed against any environment directly, in any order relative to
other environments, with no promotion requirement.

Mechanics:

1. DML lives under a separate changelog root (`dml/`) and is tracked in a **separate tracking table
   ** (`DATABASECHANGELOG_DML`, configured via `liquibase.databaseChangelogTableName`). The two
   lifecycles must never contaminate each other's history.
2. Every DML execution still requires an SQL preview (`update-sql`) and, on `protected`
   environments, a typed confirmation.
3. Every DML execution is recorded in the local audit log with the generated SQL, target connection,
   timestamp, and outcome.
4. DML changesets support Liquibase `contexts` and `labels` so one file can be scoped to specific
   environments when the author wants that.

### 7.3 Trade-off note

Free-running DML means staging and production can diverge in data. This is intentional — data fixes
are frequently environment-specific and forcing them through a pipeline causes users to bypass the
tool entirely. The mitigation is auditability, not restriction.

---

## 8. Database Support (Phase 1)

| Engine         | Liquibase support             | Driver / connector                    | Notes                                                          |
|----------------|-------------------------------|---------------------------------------|----------------------------------------------------------------|
| **MySQL**      | Core                          | `mysql-connector-j` (JDBC)            | Verify against 5.7 and 8.x                                     |
| **PostgreSQL** | Core                          | `postgresql` (JDBC)                   | Verify against 13+                                             |
| **MariaDB**    | Core                          | `mariadb-java-client` (JDBC)          | Distinct from MySQL — must not silently reuse the MySQL driver |
| **MongoDB**    | `liquibase-mongodb` extension | `mongodb-driver-sync` + extension JAR | **Not JDBC.** See §8.1                                         |

### 8.1 MongoDB is a different shape and must be treated as such

MongoDB support in Liquibase comes from the `liquibase-mongodb` extension, which uses the MongoDB
Java driver and a `mongodb://` connection string rather than a JDBC URL. Consequences that must be
reflected in the design:

- The connection form for MongoDB differs from the JDBC form; do not force a shared "JDBC URL"
  field.
- The DDL/DML distinction maps to different change types: DDL ≈ `createCollection`, `createIndex`,
  `dropIndex`; DML ≈ `insertMany`, `runCommand`, `insertOne`.
- Rollback coverage is narrower than for relational engines. The UI must show, per changeset,
  whether a rollback is defined, and must not imply rollback is available when it is not.
- The extension JAR version must match the Liquibase core version. The tool must validate this
  pairing at load time and report a clear error rather than failing at execution time.

---

## 9. Driver and Extension Management

Users obtain JARs from [mvnrepository.com](https://mvnrepository.com/) and place them in a local
directory. liquibase-ui never downloads or ships them.

```
~/.liquibase-ui/
  drivers/        # JDBC driver JARs (mysql-connector-j-8.4.0.jar, postgresql-42.7.3.jar, ...)
  extensions/     # Liquibase extension JARs (liquibase-mongodb-4.x.x.jar, mongodb-driver-sync-5.x.x.jar)
  vault.enc       # encrypted credential store
  audit.mv.db     # local audit log (embedded H2)
```

Requirements:

- Each JAR is loaded in an **isolated `URLClassLoader`** so that, for example, MySQL Connector/J 5.1
  and 8.4 can coexist for different connections. A shared classloader would make multi-version
  support impossible.
- Because `java.sql.DriverManager` refuses drivers loaded by a foreign classloader, connections are
  established through a **driver shim** that wraps the dynamically loaded `Driver` instance, or by
  calling `Driver.connect()` directly rather than going through `DriverManager`.
- On startup and on directory change, the tool scans the directories, reads each JAR's
  `META-INF/services/java.sql.Driver` and manifest, and presents a **driver inventory** with
  detected name, version, and class.
- A connection references a driver explicitly. If the referenced driver is missing, the connection
  shows as `DRIVER_MISSING` with the exact Maven coordinates needed, plus a copy-to-clipboard
  button — not a stack trace.

---

## 10. User Stories

**Setup**

- As a backend developer, I want to add a JDBC driver by copying a JAR into a folder so that I can
  connect to a database version the tool was never tested against.
- As a backend developer, I want to open an existing Git repository as a project so that
  liquibase-ui reads the changelogs my team already has.
- As a release engineer, I want to define environments with an explicit order so that the tool knows
  what "promote" means for my team.
- As a release engineer, I want to register the same logical database across three environments so
  that promotion tracks the right lineage.

**Daily use**

- As a backend developer, I want to see which changesets are pending on my dev database so that I
  know what my next `update` will do.
- As a backend developer, I want to preview the exact SQL before it runs so that I can catch a
  mistake before it reaches the database.
- As a DBA, I want to see a matrix of changesets by environment so that I can tell at a glance where
  each change has landed.
- As a DBA, I want the tool to refuse a promotion when a changeset was edited after deployment so
  that I never chase a checksum mismatch in production.

**Promotion and DML**

- As a release engineer, I want to promote a set of DDL changes from staging to production in one
  action so that I do not assemble CLI flags by hand.
- As a release engineer, I want to be told exactly why a promotion is blocked so that I can fix the
  cause rather than guess.
- As a backend developer, I want to run a data fix directly against staging without promoting it so
  that I am not forced to pollute the dev database with a staging-only correction.
- As a DBA, I want every execution recorded with its generated SQL so that I can reconstruct what
  happened during an incident.

**Edge and error cases**

- As a user with no drivers installed, I want the empty state to tell me what to download and where
  to put it so that I am not stuck on first launch.
- As a user whose database is unreachable, I want a clear connectivity error distinguishing "wrong
  credentials" from "host unreachable" from "driver missing".
- As a user with a `DATABASECHANGELOGLOCK` left locked by a crashed run, I want a guided way to
  inspect and release the lock so that I am not blocked indefinitely.

---

## 11. Functional Requirements

### 11.1 Must-Have (P0)

**FR-01 — Project management**
Create, open, and close projects. A project maps to a directory containing a `liquibase-ui.yaml`
descriptor plus changelog files.

- [ ] Opening a directory without a descriptor offers to initialize one
- [ ] The descriptor is human-readable YAML, diffable, and contains no secrets
- [ ] Recently opened projects are listed on the start screen

**FR-02 — Environment management**
Define environments with a name, integer rank, and `protected` flag.

- [ ] Ranks are unique within a project and define promotion order
- [ ] Reordering environments warns if it would invalidate existing promotion history
- [ ] At least one environment must exist before connections can be added

**FR-03 — Connection management**
Define connections per environment, each bound to a logical database and a driver.

- [ ] JDBC engines: host, port, database, URL override, username, password, driver reference
- [ ] MongoDB: connection string, database, credentials, extension reference
- [ ] "Test connection" reports success or a specific, actionable failure
- [ ] Given a connection referencing an absent driver, when the project opens, then the connection
  shows `DRIVER_MISSING` with the required Maven coordinates

**FR-04 — Driver and extension registry**
Scan `drivers/` and `extensions/`, list detected artifacts with version and driver class, and load
each in an isolated classloader.

- [ ] Two versions of the same driver can be present and used by different connections
  simultaneously
- [ ] A corrupt or non-driver JAR is reported and skipped, not fatal
- [ ] Refreshing the registry does not require an application restart

**FR-05 — Changelog browsing**
Display the DDL and DML changelog trees, with per-changeset id, author, file, checksum, and rollback
presence.

- [ ] XML, YAML, JSON, and formatted-SQL changelogs are all parsed
- [ ] `include` and `includeAll` are resolved and shown in execution order
- [ ] A changeset with no rollback defined is visually marked

**FR-06 — Status and history**
For a selected connection, show pending changesets (`status`) and applied history (`history`).

- [ ] Pending and applied are visually distinct
- [ ] History shows deployment id, execution timestamp, and execution time
- [ ] Refresh completes without blocking the UI thread

**FR-07 — SQL preview (dry run)**
Generate the SQL that an operation would execute, without executing it.

- [ ] Available for update, rollback, and DML execution
- [ ] Preview is copyable and savable to a file
- [ ] On `protected` environments, preview must be opened at least once before execution is enabled

**FR-08 — DDL execution with promotion gate**
Execute `update` against a connection, subject to §7.1.

- [ ] Given a changeset not deployed in the lower environment, when the user attempts to apply it to
  the higher one, then execution is blocked with the specific blocking reason
- [ ] Given a checksum difference against the lower environment, when promotion is attempted, then
  the tool shows a diff and blocks
- [ ] Given a rank-1 environment, when the user runs update, then no gate is applied
- [ ] A successful deployment writes a tag usable for the next promotion
- [ ] Gate override requires a typed reason and is recorded as `GATE_OVERRIDE`

**FR-09 — DML execution (ungated)**
Execute DML changesets against any environment.

- [ ] DML is tracked in `DATABASECHANGELOG_DML`, separate from DDL history
- [ ] No promotion state is consulted
- [ ] On `protected` environments, execution requires typing the connection name to confirm
- [ ] DML execution never writes to the DDL tracking table

**FR-10 — Rollback**
Roll back by tag, count, or date, using Liquibase OSS rollback.

- [ ] Rollback SQL preview is mandatory before execution
- [ ] Changesets without a rollback block are identified before the operation starts
- [ ] For MongoDB, unsupported rollback is stated explicitly rather than attempted

**FR-11 — Cross-environment overview**
A matrix of changesets (rows) by environment (columns) for a logical database, with state per cell.

- [ ] States rendered: `NOT_DEPLOYED`, `PENDING`, `DEPLOYED`, `FAILED`, `CHECKSUM_DRIFT`,
  `BLOCKED_BY_GATE`
- [ ] Clicking a cell shows the underlying `DATABASECHANGELOG` row
- [ ] The matrix remains usable at 500+ changesets (virtualized rendering)

**FR-12 — Credential security**
Store secrets encrypted, never in the project directory.

- [ ] Passwords are encrypted at rest with a key derived from a user master password
- [ ] Secrets are absent from `liquibase-ui.yaml`, from logs, and from exported audit records
- [ ] Given a project shared via Git, when a teammate opens it, then they are prompted for their own
  credentials

**FR-13 — Audit log**
Record every executed operation locally.

- [ ] Fields: timestamp, OS user, project, environment, connection, operation, changesets affected,
  generated SQL, outcome, override reason if any
- [ ] Exportable as CSV and JSON
- [ ] Append-only in normal application use

**FR-14 — Lock management**
Detect and release a stale `DATABASECHANGELOGLOCK`.

- [ ] Lock holder and lock time are displayed before any release action
- [ ] Releasing requires explicit confirmation
- [ ] The action is written to the audit log

**FR-15 — Cross-platform distribution**
Ship runnable builds for Windows, macOS (Intel and Apple Silicon), and Linux.

- [ ] Native installers produced via `jpackage` with a bundled JRE — no separate Java install
  required
- [ ] Builds are produced by CI from a tagged commit
- [ ] Application starts with no drivers present and guides the user from that state

### 11.2 Nice-to-Have (P1)

- **FR-16 — Git awareness**: show current branch and uncommitted changelog changes; warn when
  executing from a dirty working tree.
- **FR-17 — `diff` and `generate-changelog`**: compare two connections and generate a changelog from
  an existing schema (both are Liquibase OSS capabilities).
- **FR-18 — Changeset authoring assistant**: guided forms for common change types, writing valid
  XML/YAML into the changelog.
- **FR-19 — Drift detection**: scheduled or on-demand comparison of a live schema against expected
  state, reporting out-of-band changes.
- **FR-20 — Dark mode and theming**.
- **FR-21 — Import from existing `liquibase.properties`**: bootstrap environments and connections
  from files a team already has.
- **FR-22 — Connection profiles via SSH tunnel**.

### 11.3 Future Considerations (P2)

These are not built in v1, but the architecture must not preclude them.

- **FR-23** — Additional engines (Oracle, SQL Server, SQLite, H2, CockroachDB). *Requires:
  engine-specific logic behind an interface, never `if (engine == MYSQL)` scattered through the
  codebase.*
- **FR-24** — Headless/CLI mode reusing the same core for CI. *Requires: all business logic in
  engine modules with zero JavaFX dependency.*
- **FR-25** — Team mode with a shared state backend. *Requires: promotion state derived from the
  database, not from local files, so it is already portable.*
- **FR-26** — Approval workflow before production promotion.
- **FR-27** — Plugin API for custom change types.

---

## 12. Non-Functional Requirements

| Area                       | Requirement                                                                                                                                                                               |
|----------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Performance**            | Cold start ≤ 5 s. Status refresh on a 1,000-changeset changelog ≤ 3 s excluding network latency. UI never blocks — all database and Liquibase work runs off the JavaFX Application Thread |
| **Safety**                 | No destructive operation without an explicit preview step. `drop-all` is not exposed in the UI in v1                                                                                      |
| **Protected environments** | Mandatory SQL preview, typed confirmation of the connection name, and a visually distinct UI treatment (color banner)                                                                     |
| **Reliability**            | An interrupted execution must leave the tracking tables in a state Liquibase itself can recover from; the tool must never write to `DATABASECHANGELOG` directly                           |
| **Observability**          | Full Liquibase log output is visible in-app per execution and exportable for bug reports                                                                                                  |
| **Accessibility**          | Keyboard navigation for all primary flows; state is never communicated by color alone (icon + label + color)                                                                              |
| **i18n**                   | UI strings externalized from day one. English is the v1 shipping locale                                                                                                                   |
| **Portability**            | Identical behavior across Windows, macOS, and Linux; path handling must not assume a separator                                                                                            |
| **Privacy**                | No telemetry in v1. If added later, opt-in only and documented                                                                                                                            |

---

## 13. Technical Architecture

### 13.1 Module layout

```
liquibase-ui-core       Domain model, promotion gate logic, changeset state machine — no UI, no Spring Boot web
liquibase-ui-engine     Liquibase OSS integration, driver classloading, connection factory
liquibase-ui-store      Project descriptor I/O (YAML), encrypted vault, audit log (embedded H2)
liquibase-ui-app        Spring Boot + JavaFX shell, FXML views, controllers
liquibase-ui-dist       jpackage build for each target platform
```

`core` must remain free of JavaFX and of Spring web dependencies so that FR-24 (headless mode) stays
reachable.

### 13.2 Spring Boot + JavaFX integration

- The Spring context is started first with `WebApplicationType.NONE`; the JavaFX `Application` is
  launched afterwards and given the `ApplicationContext`.
- FXML controllers are Spring beans, resolved through a custom `FXMLLoader` controller factory, so
  controllers can be constructor-injected with services.
- Long-running work runs on a Spring-managed executor and publishes progress back to the FX thread
  via `Platform.runLater` or JavaFX `Task`.

### 13.3 Liquibase integration

- Liquibase is invoked **in-process via the Java API**, not by shelling out to the CLI. This gives
  structured results and error objects instead of parsed stdout.
- Each execution runs against a `Database` built from a connection obtained through the dynamically
  loaded driver.
- Commands used (all Liquibase OSS): `update`, `update-count`, `update-to-tag`, `update-sql`,
  `status`, `history`, `tag`, `validate`, `rollback`, `rollback-sql`, `changelog-sync`, `diff`,
  `generate-changelog`.

### 13.4 State and persistence

- **Source of truth for what is deployed** is always the target database's `DATABASECHANGELOG` /
  `DATABASECHANGELOG_DML` tables — never a local cache. The local store may cache for display but
  must re-read before any gate decision.
- **Project configuration** lives in `liquibase-ui.yaml` inside the project (Git-committed,
  secret-free).
- **Secrets** live in an encrypted vault under the user's home directory (AES-GCM, key derived from
  a master password via a modern KDF).
- **Audit log** lives in an embedded H2 file database under the user's home directory.

---

## 14. Licensing and Open Source Considerations

- Proposed project license: **Apache 2.0**, matching Liquibase OSS.
- **Drivers are deliberately not bundled.** Beyond version compatibility, this avoids redistribution
  questions: MySQL Connector/J is GPLv2 with a FOSS exception, MariaDB Connector/J is LGPL, while
  the PostgreSQL driver (BSD) and MongoDB driver (Apache 2.0) are permissive. Requiring the user to
  supply the JAR sidesteps the issue entirely and is a documented product decision, not an omission.
- JavaFX (OpenJFX) is GPLv2 with the Classpath Exception; bundling via `jpackage` needs a licensing
  note in the distribution `NOTICE`.
- The repository ships `LICENSE`, `NOTICE`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, and issue/PR
  templates from the first public commit.
- The Liquibase name and logo are trademarks of Liquibase Inc. The project must state clearly that
  it is an unofficial, community-built UI and must not imply endorsement.

---

## 15. Success Metrics

### Leading indicators (first 4–8 weeks after public release)

| Metric                                                      | Target              | Stretch | Measurement                             |
|-------------------------------------------------------------|---------------------|---------|-----------------------------------------|
| Time to first successful `update` for a new user            | ≤ 10 min            | ≤ 5 min | Timed usability sessions, n ≥ 5         |
| Setup completion rate (launch → first connection tested OK) | ≥ 70%               | ≥ 85%   | Usability sessions + issue reports      |
| Releases downloaded                                         | 500 in first month  | 2,000   | GitHub release asset counts             |
| Distinct external issue reporters                           | ≥ 20 in first month | ≥ 50    | GitHub                                  |
| Crash-free execution rate                                   | ≥ 95% of operations | ≥ 99%   | Issue reports referencing exported logs |

### Lagging indicators (3–6 months)

| Metric                                                       | Target                             | Measurement                  |
|--------------------------------------------------------------|------------------------------------|------------------------------|
| External contributors with a merged PR                       | ≥ 10                               | GitHub                       |
| Repeat users (report using it across multiple releases)      | Qualitative majority               | Issues, discussions, survey  |
| Reported incidents attributable to an ungated DDL deployment | 0                                  | Issue triage                 |
| Median time to first maintainer response on issues           | ≤ 72 h                             | GitHub                       |
| Community-contributed driver compatibility reports           | ≥ 15 distinct engine/version pairs | Compatibility matrix in docs |

---

## 16. Risks and Mitigations

| Risk                                                                        | Impact                        | Mitigation                                                                                                                        |
|-----------------------------------------------------------------------------|-------------------------------|-----------------------------------------------------------------------------------------------------------------------------------|
| Dynamic driver classloading is fragile across JDBC driver generations       | High — core value proposition | Prototype the classloader + driver shim in week 1 as a spike before building UI; maintain a community compatibility matrix        |
| MongoDB's non-JDBC, partially-supported model leaks into the UI abstraction | Medium                        | Model the engine abstraction around MongoDB's constraints from the start; do not retrofit it after relational support is finished |
| The promotion gate is felt as an obstacle and users route around it         | High — defeats G2             | Make the compliant path faster than the override path; make blocking reasons specific and actionable                              |
| Liquibase 4.x API changes between minor versions                            | Medium                        | Pin the Liquibase version per release; isolate all Liquibase calls behind the `engine` module                                     |
| Scope creep toward a general SQL IDE                                        | Medium                        | NG4 is explicit; every proposed feature is tested against the Problem Statement                                                   |
| Single-maintainer bus factor typical of new OSS projects                    | Medium                        | Clear architecture docs and a `good-first-issue` backlog from day one                                                             |

---

## 17. Open Questions

**Blocking — resolve before implementation starts**

| #  | Question                                                                                                                                                      | Owner                    |
|----|---------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------------|
| Q1 | Is tag-based promotion (`update-to-tag`) sufficient, or is a contiguous-prefix `update-count` needed as the primary mechanism? Affects the entire gate design | Engineering              |
| Q2 | Can two versions of the same JDBC driver reliably coexist in isolated classloaders across all four engines? Needs a spike                                     | Engineering              |
| Q3 | Is a single project = single Git repository the right boundary, or must one project span repositories?                                                        | Product + early adopters |
| Q4 | Master password vs. OS keychain (Keychain / DPAPI / libsecret) for the credential vault — keychain is better UX but triples platform-specific code            | Engineering + Security   |

**Non-blocking — resolve during implementation**

| #  | Question                                                                                                           | Owner       |
|----|--------------------------------------------------------------------------------------------------------------------|-------------|
| Q5 | Should promotion state be derived purely from `DATABASECHANGELOG`, or also persisted locally for offline viewing?  | Engineering |
| Q6 | How are environments with more than one database *of the same logical database* handled (e.g. sharded production)? | Product     |
| Q7 | What is the minimum viable presentation of a checksum diff so a non-DBA can act on it?                             | Design      |
| Q8 | Does the audit log need tamper-evidence (hash chaining) in v1, or is append-only sufficient?                       | Security    |
| Q9 | Which Liquibase 4.x minor version do we pin for the first release?                                                 | Engineering |

---

## 18. Timeline and Phasing

No external hard deadline. Phasing is designed so that each milestone is independently useful and
testable.

**M0 — Spike (2 weeks)**
Prove the two riskiest assumptions: isolated driver classloading with a working `DriverShim` across
MySQL/PostgreSQL/MariaDB, and in-process Liquibase execution from a Spring Boot + JavaFX shell.
*Exit criteria: a hardcoded connection runs `update` from the GUI using a JAR dropped
into `drivers/`.*

**M1 — Single environment, single database (4 weeks)**
FR-01, FR-03, FR-04, FR-05, FR-06, FR-07, FR-12. Relational engines only. *Exit criteria: a user can
manage one database end to end with preview and status.*

**M2 — Multi-environment and the promotion gate (4 weeks)**
FR-02, FR-08, FR-09, FR-11, FR-13. This is the milestone that makes the product distinct. *Exit
criteria: promotion blocks correctly for missing deployment, checksum drift, and gaps; DML runs
ungated with separate tracking.*

**M3 — MongoDB and rollback (3 weeks)**
MongoDB via `liquibase-mongodb`, FR-10, FR-14. *Exit criteria: a MongoDB logical database is
promotable through the same pipeline, with rollback limitations shown honestly.*

**M4 — Packaging and public release (3 weeks)**
FR-15, documentation, CI-built installers for three platforms, contribution guidelines, first tagged
release. *Exit criteria: a new user on a clean machine installs and completes their first migration
in under 10 minutes.*

**Post-v1**: P1 backlog (FR-16 through FR-22), prioritized by issues filed after release rather than
by this document.

---

## 19. Appendix — Glossary

| Term                      | Definition                                                                                                    |
|---------------------------|---------------------------------------------------------------------------------------------------------------|
| **Changeset**             | The atomic unit of change in Liquibase, identified by `id` + `author` + `filename`                            |
| **Changelog**             | A file listing changesets in execution order                                                                  |
| **DATABASECHANGELOG**     | The Liquibase-managed table recording applied changesets                                                      |
| **DATABASECHANGELOGLOCK** | The Liquibase-managed table preventing concurrent executions                                                  |
| **Checksum drift**        | A changeset's current content no longer matches the `MD5SUM` recorded at deployment                           |
| **Promotable prefix**     | The longest contiguous run of changesets, from the top of a changelog, deployed in the next-lower environment |
| **Protected environment** | An environment flagged as requiring additional confirmation before any execution                              |
| **Logical database**      | One database identity tracked across multiple environments                                                    |
