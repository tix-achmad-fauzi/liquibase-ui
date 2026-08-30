# Product Requirements Document — liquibase-ui (v1 / M0 + M1)

| Field                 | Value                                             |
|-----------------------|---------------------------------------------------|
| **Product**           | liquibase-ui                                      |
| **Type**              | Open source cross-platform desktop application    |
| **Status**            | Draft v0.1 — for review                           |
| **Version**           | docs/v1 — M0 spike + M1 single environment        |
| **Builds on**         | — (first implementation milestone)                |
| **Last updated**      | 2026-08-30                                        |
| **Runtime**           | Java 25 LTS                                       |
| **Application stack** | Spring Boot 4.x, JavaFX 25 LTS, Liquibase OSS 4.x |
| **Proposed license**  | Apache License 2.0                                |
| **Technical spec**    | [TECH.md](./TECH.md)                              |

### Scope (this version)

M0 risk spikes plus M1: project setup, relational connections (MySQL, PostgreSQL, MariaDB),
driver registry, changelog browsing, status/history, SQL preview, ungated DDL update on a single
environment, and encrypted credentials. Audit **storage foundation** only (no audit UI/export).

### Out of scope (later versions)

- Multi-environment promotion gate → [v2](../v2/)
- DML execution, cross-environment matrix → [v2](../v2/)
- MongoDB, rollback, lock management → [v3](../v3/)
- Native installers and public release → [v4](../v4/)

### Inherited constraints (apply to all work)

- Liquibase is the authority for deployment state; never write to `DATABASECHANGELOG` directly.
- Secrets never appear in `liquibase-ui.yaml`, logs, or exports.
- All database and Liquibase work runs off the JavaFX Application Thread.
- Drivers are user-supplied; the application never bundles or downloads JDBC JARs.
- `core` must remain free of JavaFX and Spring web dependencies.
- No destructive operation without an explicit preview step; `drop-all` is not exposed.

---

## 1. Summary

liquibase-ui is a desktop GUI for [Liquibase Open Source](https://docs.liquibase.com/) that lets
teams manage database migrations across multiple environments and multiple databases from one place.
**This version** delivers the foundation: open a project, connect one relational database, browse
changelogs, preview SQL, and run `update` on a single (rank-1) environment with encrypted
credentials. Database drivers are not bundled — users drop JDBC JAR files into a local `drivers/`
directory.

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

## 3. Goals (relevant to v1)

| #  | Goal                                                                     | How we know it succeeded                                                                           |
|----|--------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------|
| G4 | Support new database versions without shipping a new application release | A user can add support for an untested driver version by copying one JAR file, with no rebuild     |
| G5 | Reduce time to first successful migration for a new user                 | A new user connects a database and runs their first `update` in under 10 minutes from first launch |

Goals G1–G3 (cross-environment visibility, promotion gate, free-running DML) are delivered in
[v2](../v2/).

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
| NG7 | Bundling JDBC drivers in the distribution                                                                                                 | Licensing and version-compatibility reasons; drivers are user-supplied by design                                |

---

## 5. Target Users

| Persona                       | Description                                                             | Primary need (v1)                                           |
|-------------------------------|-------------------------------------------------------------------------|-------------------------------------------------------------|
| **Backend developer**         | Writes changesets, deploys to dev constantly, rarely touches production | Fast local iteration, clear feedback when a changeset fails |
| **Release engineer / DevOps** | Owns the promotion of changes toward production                         | Dry-run preview (promotion gate in v2)                      |
| **DBA**                       | Reviews and approves what reaches production; owns data integrity       | Generated SQL preview before execution                      |
| **Tech lead**                 | Accountable for the state of all environments                           | Cross-environment overview (v2)                             |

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
           ├── DDL changelog root  (promotion-gated in v2+)
           └── DML changelog root  (free-running in v2+)
```

- **Project** — a directory on disk containing changelog files, plus a `liquibase-ui.yaml` project
  descriptor. Committed to Git.
- **Environment** — a named tier with an explicit integer **rank**. In v1, a single rank-1
  environment is sufficient for end-to-end operation. Full rank management and `protected` flags
  ship in [v2](../v2/).
- **Logical database** — a database identity. In v1, one logical database with one connection is
  sufficient.
- **DatabaseConnection** — an engine type, JDBC URL, driver reference, and a credential reference.
  Non-secret parts are committed; secrets are not (§12).
- **Changeset state** — per changeset, per connection: `NOT_DEPLOYED`, `PENDING`, `DEPLOYED`,
  `FAILED`. States `CHECKSUM_DRIFT` and `BLOCKED_BY_GATE` apply from v2 onward.

---

## 7. Database Support (v1 — relational only)

| Engine         | Liquibase support | Driver / connector           | Notes                                                          |
|----------------|-------------------|------------------------------|----------------------------------------------------------------|
| **MySQL**      | Core              | `mysql-connector-j` (JDBC)   | Verify against 5.7 and 8.x                                     |
| **PostgreSQL** | Core              | `postgresql` (JDBC)          | Verify against 13+                                             |
| **MariaDB**    | Core              | `mariadb-java-client` (JDBC) | Distinct from MySQL — must not silently reuse the MySQL driver |

MongoDB support is specified in [v3](../v3/PRD.md).

---

## 8. Driver and Extension Management

Users obtain JARs from [mvnrepository.com](https://mvnrepository.com/) and place them in a local
directory. liquibase-ui never downloads or ships them.

```
~/.liquibase-ui/
  drivers/        # JDBC driver JARs (mysql-connector-j-8.4.0.jar, postgresql-42.7.3.jar, ...)
  extensions/     # Liquibase extension JARs (scanned; MongoDB in v3)
  vault.enc       # encrypted credential store
  audit.mv.db     # local audit log (embedded H2; UI in v2)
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

## 9. User Stories

**Setup**

- As a backend developer, I want to add a JDBC driver by copying a JAR into a folder so that I can
  connect to a database version the tool was never tested against.
- As a backend developer, I want to open an existing Git repository as a project so that
  liquibase-ui reads the changelogs my team already has.

**Daily use**

- As a backend developer, I want to see which changesets are pending on my dev database so that I
  know what my next `update` will do.
- As a backend developer, I want to preview the exact SQL before it runs so that I can catch a
  mistake before it reaches the database.

**Edge and error cases**

- As a user with no drivers installed, I want the empty state to tell me what to download and where
  to put it so that I am not stuck on first launch.
- As a user whose database is unreachable, I want a clear connectivity error distinguishing "wrong
  credentials" from "host unreachable" from "driver missing".

Stories for promotion, DML, matrix, rollback, and locks are in [v2](../v2/) and [v3](../v3/).

---

## 10. Functional Requirements

### FR-01 — Project management

Create, open, and close projects. A project maps to a directory containing a `liquibase-ui.yaml`
descriptor plus changelog files.

- [ ] Opening a directory without a descriptor offers to initialize one
- [ ] The descriptor is human-readable YAML, diffable, and contains no secrets
- [ ] Recently opened projects are listed on the start screen

### FR-03 — Connection management

Define connections per environment, each bound to a logical database and a driver.

- [ ] JDBC engines: host, port, database, URL override, username, password, driver reference
- [ ] "Test connection" reports success or a specific, actionable failure
- [ ] Given a connection referencing an absent driver, when the project opens, then the connection
  shows `DRIVER_MISSING` with the required Maven coordinates

MongoDB connection shape is specified in [v3](../v3/PRD.md).

### FR-04 — Driver and extension registry

Scan `drivers/` and `extensions/`, list detected artifacts with version and driver class, and load
each in an isolated classloader.

- [ ] Two versions of the same driver can be present and used by different connections
  simultaneously
- [ ] A corrupt or non-driver JAR is reported and skipped, not fatal
- [ ] Refreshing the registry does not require an application restart

### FR-05 — Changelog browsing

Display the DDL changelog tree (DML tree browsable when configured; DML execution in v2), with
per-changeset id, author, file, checksum, and rollback presence.

- [ ] XML, YAML, JSON, and formatted-SQL changelogs are all parsed
- [ ] `include` and `includeAll` are resolved and shown in execution order
- [ ] A changeset with no rollback defined is visually marked

### FR-06 — Status and history

For a selected connection, show pending changesets (`status`) and applied history (`history`).

- [ ] Pending and applied are visually distinct
- [ ] History shows deployment id, execution timestamp, and execution time
- [ ] Refresh completes without blocking the UI thread

### FR-07 — SQL preview (dry run)

Generate the SQL that an operation would execute, without executing it.

- [ ] Available for update (rollback preview in v3)
- [ ] Preview is copyable and savable to a file

Protected-environment preview gate before execution is fully enforced when `protected` flag
management ships in [v2](../v2/).

### FR-12 — Credential security

Store secrets encrypted, never in the project directory.

- [ ] Passwords are encrypted at rest with a key derived from a user master password
- [ ] Secrets are absent from `liquibase-ui.yaml`, from logs, and from exported audit records
- [ ] Given a project shared via Git, when a teammate opens it, then they are prompted for their own
  credentials

### v1 execution (ungated DDL update)

In M1, execute Liquibase `update` against a single rank-1 connection after mandatory SQL preview
and user confirmation. No promotion gate (that is [FR-08 in v2](../v2/PRD.md)). Successful runs
append audit start/terminal events to local storage (UI in v2).

---

## 11. Non-Functional Requirements

| Area              | Requirement                                                                                                                                                                               |
|-------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **Performance**   | Cold start ≤ 5 s. Status refresh on a 1,000-changeset changelog ≤ 3 s excluding network latency. UI never blocks — all database and Liquibase work runs off the JavaFX Application Thread |
| **Safety**        | No destructive operation without an explicit preview step. `drop-all` is not exposed in the UI in v1                                                                                      |
| **Reliability**   | An interrupted execution must leave the tracking tables in a state Liquibase itself can recover from; the tool must never write to `DATABASECHANGELOG` directly                           |
| **Observability** | Full Liquibase log output is visible in-app per execution and exportable for bug reports                                                                                                  |
| **Accessibility** | Keyboard navigation for all primary flows; state is never communicated by color alone (icon + label + color)                                                                              |
| **i18n**          | UI strings externalized from day one. English is the v1 shipping locale                                                                                                                   |
| **Privacy**       | No telemetry in v1. If added later, opt-in only and documented                                                                                                                            |

---

## 12. Technical Architecture (summary)

See [TECH.md](./TECH.md) for full detail.

```
liquibase-ui-core       Domain model — no UI, no Spring Boot web
liquibase-ui-engine     Liquibase OSS integration, driver classloading, connection factory
liquibase-ui-store      Project descriptor I/O (YAML), encrypted vault, audit log (embedded H2)
liquibase-ui-app        Spring Boot + JavaFX shell, FXML views, controllers
liquibase-ui-dist       jpackage build (implemented in v4)
```

- Spring context starts with `WebApplicationType.NONE`; JavaFX launches afterward.
- Liquibase is invoked **in-process via the Java API**, not by shelling out to the CLI.
- **Source of truth** for deployment state is the target database's `DATABASECHANGELOG` table.

---

## 13. Risks and Mitigations (v1)

| Risk                                                                  | Impact                        | Mitigation                                                                                                                 |
|-----------------------------------------------------------------------|-------------------------------|----------------------------------------------------------------------------------------------------------------------------|
| Dynamic driver classloading is fragile across JDBC driver generations | High — core value proposition | Prototype the classloader + driver shim in week 1 as a spike before building UI; maintain a community compatibility matrix |
| Liquibase 4.x API changes between minor versions                      | Medium                        | Pin the Liquibase version per release; isolate all Liquibase calls behind the `engine` module                              |
| Scope creep toward a general SQL IDE                                  | Medium                        | NG4 is explicit; every proposed feature is tested against the Problem Statement                                            |

---

## 14. Open Questions (resolve in v1)

| #  | Question                                                                                                                                           | Owner                    |
|----|----------------------------------------------------------------------------------------------------------------------------------------------------|--------------------------|
| Q2 | Can two versions of the same JDBC driver reliably coexist in isolated classloaders across all four engines? Needs a spike                          | Engineering              |
| Q3 | Is a single project = single Git repository the right boundary, or must one project span repositories?                                             | Product + early adopters |
| Q4 | Master password vs. OS keychain (Keychain / DPAPI / libsecret) for the credential vault — keychain is better UX but triples platform-specific code | Engineering + Security   |
| Q9 | Which Liquibase 4.x minor version do we pin for the first release?                                                                                 | Engineering              |

Q1 (promotion mechanism) and Q5–Q8 are tracked in [v2](../v2/PRD.md).

---

## 15. Timeline and Exit Criteria

**M0 — Spike (2 weeks)**

Prove isolated driver classloading with a working `DriverShim` across MySQL/PostgreSQL/MariaDB, and
in-process Liquibase execution from a Spring Boot + JavaFX shell.

*Exit criteria: a hardcoded connection runs `update` from the GUI using a JAR dropped into
`drivers/`.*

**M1 — Single environment, single database (4 weeks)**

FR-01, FR-03, FR-04, FR-05, FR-06, FR-07, FR-12. Relational engines only.

*Exit criteria: a user can manage one database end to end with preview and status.*

---

## 16. Appendix — Glossary

| Term                  | Definition                                                                         |
|-----------------------|------------------------------------------------------------------------------------|
| **Changeset**         | The atomic unit of change in Liquibase, identified by `id` + `author` + `filename` |
| **Changelog**         | A file listing changesets in execution order                                       |
| **DATABASECHANGELOG** | The Liquibase-managed table recording applied changesets                           |
| **Logical database**  | One database identity tracked across multiple environments (v2+)                   |
