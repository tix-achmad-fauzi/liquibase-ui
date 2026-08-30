# Technical Specification — liquibase-ui (v1 / M0 + M1)

| Field             | Value                                             |
|-------------------|---------------------------------------------------|
| Product           | liquibase-ui                                      |
| Document type     | Technical Specification Document                  |
| Status            | Draft v0.1                                        |
| Version           | docs/v1 — M0 spike + M1 single environment        |
| Builds on         | — (first implementation milestone)                |
| Source            | [PRD.md](./PRD.md), Draft v0.1 dated 2026-08-30   |
| Runtime           | Java 25 LTS                                       |
| Application stack | Spring Boot 4.x, JavaFX 25 LTS, Liquibase OSS 4.x |
| Build             | Maven multi-module project                        |
| License           | Apache License 2.0                                |

### Scope (this version)

Module skeleton, driver classloader spike, relational engine adapters, project descriptor, vault,
changelog browse/validate, status/history, SQL preview, ungated DDL update on rank-1 environment,
audit event persistence (no audit UI/export). Promotion gate, DML separation, matrix, MongoDB,
rollback, locks, and packaging are deferred to later versions.

### Inherited constraints

See [PRD.md § Inherited constraints](./PRD.md#inherited-constraints-apply-to-all-work).

---

## 1. Purpose

This document defines the technical design for the M0+M1 milestone: prove isolated JDBC driver
loading and in-process Liquibase execution from a Spring Boot + JavaFX shell, then deliver
single-environment project and connection management with preview-gated DDL update.

Requirement identifiers such as `FR-03` refer to [PRD.md](./PRD.md).

### 1.1 Design priorities

When requirements conflict, implementation decisions follow this order:

1. Prevent unintended or unqualified database changes.
2. Preserve Liquibase as the authority for execution and deployment state.
3. Keep secrets out of projects, logs, previews, and audit exports.
4. Keep the JavaFX UI responsive.
5. Produce actionable errors instead of exposing implementation exceptions.
6. Preserve future reuse of the application core in a headless mode.

---

## 2. Scope

### 2.1 Included in v1

- Project initialization and descriptor management (FR-01).
- Logical databases and per-environment connections — single environment sufficient (FR-03).
- User-supplied JDBC driver discovery and isolated classloading (FR-04).
- MySQL, PostgreSQL, and MariaDB support.
- Changelog parsing and browsing (FR-05).
- Database status, history, SQL preview, and ungated DDL update (FR-06, FR-07).
- Encrypted local credentials (FR-12).
- Audit start/terminal event persistence (foundation for FR-13 in v2).

### 2.2 Explicitly excluded (later versions)

- Ordered environments UI, promotion gate, DML execution → [v2](../v2/)
- Cross-environment matrix, audit UI/export → [v2](../v2/)
- MongoDB, rollback, lock management → [v3](../v3/)
- Native installers → [v4](../v4/)
- Web/server mode, bundled drivers, direct writes to Liquibase tracking tables, `drop-all`.

---

## 3. Architectural Decisions

### 3.1 Accepted baseline decisions

| ID    | Decision                                                                           | Rationale                                                                                                |
|-------|------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------|
| AD-01 | Use a Maven multi-module build.                                                    | Strong Java module support, mature Liquibase/Spring tooling, and straightforward `jpackage` integration. |
| AD-02 | Run Spring Boot with `WebApplicationType.NONE`.                                    | The product is a desktop process and must not expose an HTTP server.                                     |
| AD-03 | Use ports-and-adapters boundaries in `core`.                                       | Domain and use-case logic remain independent of JavaFX, Spring, Liquibase, H2, and filesystem details.   |
| AD-04 | Invoke Liquibase in-process through a single engine adapter.                       | Avoids CLI output parsing and confines Liquibase minor-version changes.                                  |
| AD-07 | Use direct `java.sql.Driver.connect()` for dynamically loaded JDBC drivers.        | Avoids `DriverManager` classloader visibility restrictions and global registration leaks.                |
| AD-08 | Use embedded H2 through JDBC for audit storage, without Spring Data JPA.           | Audit operations are simple, explicit SQL is predictable, and startup/runtime overhead remains low.      |
| AD-09 | Use AES-256-GCM for vault entries and Argon2id for master-password key derivation. | Provides authenticated encryption and a memory-hard KDF.                                                 |

AD-05, AD-06, and AD-10 (promotion re-read, immutable plans, DDL/DML separation) are specified in
[v2](../v2/TECH.md).

### 3.2 Decisions still open (resolve in v1)

| ID    | Decision needed                        | Default used by this specification                                                       | Deadline  |
|-------|----------------------------------------|------------------------------------------------------------------------------------------|-----------|
| OD-01 | Project boundary                       | One project maps to exactly one repository/directory.                                    | Before M1 |
| OD-02 | JDBC multi-version isolation viability | Supported through one artifact runtime per connection; validate with a spike.            | M0 exit   |
| OD-03 | Vault UX                               | Master-password vault for v1; keep a `SecretStore` port for future OS keychain adapters. | Before M1 |
| OD-04 | Liquibase version                      | Pin one tested Liquibase 4.x minor in the parent POM; no floating ranges.                | M0 start  |

Any change to a default requires an Architecture Decision Record under [docs/adr/](../adr/).

---

## 4. System Context

```text
                         Git-managed project directory
                      ┌──────────────────────────────┐
                      │ liquibase-ui.yaml            │
                      │ DDL changelogs               │
                      └──────────────┬───────────────┘
                                     │
┌──────────────┐     UI actions      ▼
│ Desktop user │ ─────────────► liquibase-ui
└──────────────┘                 desktop process
                                     │
          ┌──────────────────────────┼───────────────────────────┐
          │                          │                           │
          ▼                          ▼                           ▼
~/.liquibase-ui/            Target database            User-selected exports
drivers/, vault.enc,         MySQL/PostgreSQL/MariaDB   SQL previews, logs
audit.mv.db
```

---

## 5. Module and Dependency Architecture

### 5.1 Repository layout

```text
liquibase-ui/
├── pom.xml
├── liquibase-ui-core/
├── liquibase-ui-engine/
├── liquibase-ui-store/
├── liquibase-ui-app/
├── liquibase-ui-dist/          # skeleton only in v1
├── docs/
│   ├── v1/ … v6/
│   └── adr/
├── PRD.md                      # index stub
└── TECH.md                     # index stub
```

### 5.2 Dependency direction

```text
liquibase-ui-app ─────► liquibase-ui-core
       │                       ▲
       ├────────► liquibase-ui-engine
       │                       │
       └────────► liquibase-ui-store
                               │
liquibase-ui-engine ───────────┘ (implements core ports)
liquibase-ui-store  ───────────┘ (implements core ports)
```

`core` MUST NOT depend on the other modules.

### 5.3 Module responsibilities (v1)

- **core** — Domain model, ports, use-case services for project, connection, changelog, status,
  operation planning (preview/update without gate), typed errors.
- **engine** — Liquibase facade, JDBC artifact scanning/classloaders, relational adapters, status,
  history, preview, update.
- **store** — YAML descriptor I/O, vault, audit schema + append-only repository, preferences, paths.
- **app** — JavaFX shell, FXML, controllers, background executor, start screen, project/connection/
  changelog/status/preview views.

Controllers MUST contain no Liquibase or persistence business logic.

---

## 6. Domain Model

### 6.1 Identifiers

| Type                | Key fields and invariants                      |
|---------------------|------------------------------------------------|
| `ProjectId`         | UUID                                           |
| `EnvironmentId`     | UUID                                           |
| `LogicalDatabaseId` | UUID                                           |
| `ConnectionId`      | UUID                                           |
| `CredentialId`      | UUID; resolves only through `SecretStore`      |
| `ArtifactId`        | SHA-256 digest plus detected artifact identity |
| `ChangesetKey`      | normalized file path + author + id             |
| `OperationId`       | UUID generated when planning begins            |
| `EnvironmentRank`   | positive integer; v1 uses rank 1 only          |
| `Checksum`          | algorithm/version and canonical checksum text  |

### 6.2 Aggregates

```text
Project
├── id, name, descriptorVersion, rootPath
├── environments[]          # at least one required
├── logicalDatabases[]
├── connections[]
└── changelogSets[]         # ddlRoot required; dmlRoot optional in v1
```

Invariants: at least one environment before a connection; no secrets in configuration.

### 6.3 Changeset state (v1)

| State          | Meaning                                                              |
|----------------|----------------------------------------------------------------------|
| `NOT_DEPLOYED` | Not recorded on this connection                                      |
| `PENDING`      | Not deployed and eligible for update                                 |
| `DEPLOYED`     | Matching changeset key and checksum recorded by Liquibase            |
| `FAILED`       | Latest audited attempt failed; database state re-read before display |

---

## 7. Core Ports and Use Cases (v1)

### 7.1 Ports

```java
public interface ProjectRepository { /* load, initialize, save, recent projects */

}

public interface SecretStore { /* unlock, get, put, delete, lock */

}

public interface AuditRepository { /* append and query only */

}

public interface ArtifactRegistry { /* scan, resolve, acquire runtime */

}

public interface ChangelogInspector { /* parse, validate, list normalized changesets */

}

public interface DatabaseStateReader { /* status, history, checksums */

}

public interface MigrationEngine { /* preview and execute validated plans */

}

public interface ClockPort { /* deterministic timestamps */

}

public interface OsUserProvider { /* local user identity for audit */

}
```

### 7.2 Use-case services (v1)

| Service             | Responsibilities                                               |
|---------------------|----------------------------------------------------------------|
| `ProjectService`    | Initialize/open/validate/save projects                         |
| `ConnectionService` | Resolve artifacts/secrets, test connections, classify failures |
| `ChangelogService`  | Validate roots and produce normalized ordered trees            |
| `StatusService`     | Read live status/history and compute display states            |
| `OperationPlanner`  | Build preview plans for DDL update                             |
| `ExecutionService`  | Preview-gated update and append audit results                  |

Mutating use cases MUST be serialized per connection with an in-process connection operation lock.

---

## 8. Project Descriptor

### 8.1 Location

`<project-root>/liquibase-ui.yaml` — UTF-8, secret-free, Git-committed. Atomic write via temp file

+ replace; `liquibase-ui.yaml.bak` for recovery only.

### 8.2 v1 schema (excerpt)

```yaml
schemaVersion: 1
project:
  id: "e9f49603-e8b4-42d6-ae07-7f78f433d247"
  name: "commerce-platform"

environments:
  - id: "f0fd0b61-2e52-4a80-a775-84ed235344fb"
    name: "dev"
    rank: 1
    protected: false

logicalDatabases:
  - id: "3ac2ae61-a354-450f-9776-9449dab7a103"
    name: "orders"
    changelogs:
      ddl: "db/orders/ddl/db.changelog-master.yaml"
      dml: "db/orders/dml/db.changelog-master.yaml"

connections:
  - id: "52354fe7-e047-4d13-b5ce-a4b6dfde4cd3"
    name: "orders-dev"
    environmentId: "f0fd0b61-2e52-4a80-a775-84ed235344fb"
    logicalDatabaseId: "3ac2ae61-a354-450f-9776-9449dab7a103"
    engine: "POSTGRESQL"
    endpoint:
      host: "localhost"
      port: 5432
      database: "orders"
      jdbcUrlOverride: null
    username: "orders_app"
    credentialRef: "b121db06-d479-4295-a391-17d14b2fea18"
    artifactRef:
      sha256: "user-recorded-artifact-digest"
      mavenCoordinates: "org.postgresql:postgresql:version"
```

### 8.3 Validation

- Names: trimmed, non-empty, max 100 Unicode code points.
- IDs: valid UUIDs, unique by entity type.
- Rank: integer ≥ 1 and unique.
- Relative changelog paths must not escape project root.
- Secret-like YAML keys rejected.

---

## 9. Driver and Extension Runtime

### 9.1 Application directories

```text
~/.liquibase-ui/
├── drivers/
├── extensions/       # scanned; MongoDB bundles in v3
├── vault.enc
├── audit.mv.db
├── preferences.yaml
├── logs/
└── temp/
```

### 9.2 Artifact scanning

At startup and on refresh: enumerate `.jar` files, compute SHA-256, read manifest and
`META-INF/services/java.sql.Driver`, publish immutable registry snapshot. Malformed JARs affect only
their entry; scanner errors MUST NOT prevent startup.

### 9.3 Classloader isolation

Each artifact has an `ArtifactRuntime` with `IsolatedArtifactClassLoader`. Rules:

- JDBC via `Driver.connect(url, properties)` — not `DriverManager`.
- Thread context classloader set only within bounded engine calls.
- Reference-counted runtimes; refresh creates new snapshot.
- Missing digest → `DRIVER_MISSING`.

### 9.4 Security boundary

Classloader isolation is **not a sandbox**. Driver inventory UI MUST warn that user JARs run with
application OS permissions.

---

## 10. Database Engine Abstraction (relational)

Initial adapters: `PostgresqlEngineAdapter`, `MysqlEngineAdapter`, `MariaDbEngineAdapter`.

MySQL and MariaDB remain distinct registrations.

### 10.1 Connection lifecycle

1. Resolve descriptor and artifact runtime.
2. Resolve credential for operation duration only.
3. Open connection via adapter; create Liquibase `Database`.
4. Execute in try-with-resources; clear secrets; close deterministically.

No connection pools in v1.

### 10.2 Error taxonomy (v1 subset)

| Error code                | User action                                  |
|---------------------------|----------------------------------------------|
| `DRIVER_MISSING`          | Install the explicitly referenced artifact.  |
| `DRIVER_INVALID`          | Replace corrupt/unsupported JAR.             |
| `AUTHENTICATION_FAILED`   | Update local credentials.                    |
| `HOST_UNREACHABLE`        | Check host, port, VPN, firewall, and DNS.    |
| `DATABASE_NOT_FOUND`      | Correct database/catalog name.               |
| `CHANGELOG_INVALID`       | Open validation details and source location. |
| `LOCKED`                  | Lock management in v3.                       |
| `UNEXPECTED_ENGINE_ERROR` | Export sanitized logs for diagnosis.         |

---

## 11. Changelog Discovery and Validation

Liquibase parses XML, YAML, JSON, and formatted SQL; resolves `include` and `includeAll`. Normalized
tree records execution index, changeset key, checksum, contexts, labels, rollback capability.

Before mutation: resolve includes from project root, run Liquibase validation, compute changelog
digest.

---

## 12. Preview and Execution (v1 — ungated DDL update)

### 12.1 Flow

1. Parse and validate DDL changelog.
2. Read target status.
3. Generate update SQL (`update-sql`).
4. Present preview (copyable, savable).
5. User confirms operation.
6. Execute Liquibase `update`.
7. Append `OPERATION_STARTED` before mutation and terminal audit event after.

No promotion gate in v1. Immutable plan fingerprints and gate evaluation ship
in [v2](../v2/TECH.md).

### 12.2 Concurrency

All engine/store I/O on background threads; JavaFX controls touched only on FX Application Thread.

---

## 13. Credential Vault

`vault.enc` uses Argon2id KDF and AES-256-GCM per entry. Derived key in memory while unlocked;
auto-lock on inactivity and exit. No password recovery in v1.

Secrets MUST be redacted from logs, previews, YAML, and exceptions. POSIX owner-only permissions
where supported.

---

## 14. Audit Log (foundation only)

Embedded H2 at `~/.liquibase-ui/audit.mv.db`. Store module maintains `schema_version` and
migrations.

Core table `audit_event` (see [v2 TECH §19](../v2/TECH.md) for full schema). v1 implements:

- Append-only repository (insert + query).
- `OPERATION_STARTED` committed before Liquibase invocation.
- Terminal event on success/failure/cancel when possible.

Audit UI, export, and `GATE_OVERRIDE` events ship in v2.

---

## 15. Desktop Application Design

### 15.1 Startup

1. JavaFX launcher → Spring (`WebApplicationType.NONE`) → validate dirs → audit schema → background
   artifact scan → start screen.

Cold start ≤ 5 s; first frame MUST NOT wait for artifact scan completion.

### 15.2 Navigation (v1 views)

1. Start/recent projects.
2. Project overview.
3. Connections.
4. Driver inventory.
5. Changelog browser.
6. Connection status/history.
7. Operation preview and execution progress.
8. Settings/vault.

### 15.3 FXML and DI

Controllers are Spring beans; `FXMLLoader` uses `ApplicationContext::getBean`. Strings in resource
bundles from day one.

---

## 16. Logging and Diagnostics

SLF4J + Logback under `~/.liquibase-ui/logs/`. Central sanitizer redacts credentials and URL
user-info. SQL not written to general logs by default. No telemetry in v1.

---

## 17. Security Model (v1)

Required controls: authenticated encryption for secrets; no secrets in committed config; mandatory
preview for update; safe YAML loading; ZIP/JAR size limits; path containment checks.

Threat model MUST be completed before M1 exits.

Non-goals: sandboxing user JARs; multi-user authorization.

---

## 18. Performance Targets

| Scenario                          | Target                          |
|-----------------------------------|---------------------------------|
| Cold start to usable start screen | ≤ 5 s                           |
| Status refresh, 1,000 changesets  | ≤ 3 s excluding network latency |
| Preview generation                | Progress visible within 500 ms  |
| Memory at idle                    | Establish budget in M0          |

---

## 19. Build and Testing (v1)

### 19.1 Parent POM

Java 25, pinned Liquibase/JavaFX/Spring/H2 versions, Maven Wrapper, JaCoCo, architecture tests.

### 19.2 Test layers

- **Unit** — Descriptor validation, error classification, vault crypto, redaction (`core` without
  Spring).
- **Contract** — Relational adapters: connect, parse, status, history, preview, update.
- **Integration** — Testcontainers for PostgreSQL, MySQL, MariaDB with isolated classloader path.
- **Desktop** — TestFX (or equivalent) for start screen, connection test, preview flow.

M0 spike exit: MySQL/PostgreSQL/MariaDB driver versions coexist; GUI `update` with dropped-in JARs.

M1 exit: one relational database operated end-to-end with no secret leakage.

---

## 20. Requirements Traceability (v1)

| Requirement              | Sections | Verification                   |
|--------------------------|----------|--------------------------------|
| FR-01 Project management | 6, 8, 15 | Unit + UI integration          |
| FR-03 Connections        | 6, 8, 10 | Adapter contract tests         |
| FR-04 Driver registry    | 9        | Isolation spike + integration  |
| FR-05 Changelog browsing | 11, 15   | Format fixtures + UI tests     |
| FR-06 Status/history     | 7, 10    | Adapter contract + performance |
| FR-07 SQL preview        | 12       | Integration + UI               |
| FR-12 Credentials        | 13, 17   | Crypto, permissions, redaction |

---

## Appendix A — Package Structure

```text
io.github.liquibaseui.core
├── domain/{project,changelog,connection,operation}
├── port, service, error

io.github.liquibaseui.engine
├── liquibase, artifact, jdbc, error

io.github.liquibaseui.store
├── project, vault, audit, preferences, path

io.github.liquibaseui.app
├── bootstrap, config, navigation, task, view, viewmodel, i18n
```

## Appendix B — Architecture Enforcement

- `core` has no dependency on JavaFX, Spring, Liquibase, H2, or store/engine/app packages.
- Liquibase types do not leave `engine`.
- Secret values do not appear in descriptor or audit DTOs.
- No direct SQL to Liquibase tracking tables.

## Appendix C — Follow-up ADRs

See [docs/adr/README.md](../adr/README.md). ADR-002 (classloader), ADR-003 (vault), ADR-004
(Liquibase pin) should be written during M0/M1.
