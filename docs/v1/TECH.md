# Technical Specification — liquibase-ui

| Field             | Value                                             |
|-------------------|---------------------------------------------------|
| Product           | liquibase-ui                                      |
| Document type     | Technical Specification Document                  |
| Status            | Draft v0.1                                        |
| Source            | `PRD.md`, Draft v0.1 dated 2026-08-30             |
| Target release    | v1                                                |
| Runtime           | Java 25 LTS                                       |
| Application stack | Spring Boot 4.x, JavaFX 25 LTS, Liquibase OSS 4.x |
| Build             | Maven multi-module project                        |
| Distribution      | `jpackage` native installers with bundled JRE     |
| License           | Apache License 2.0                                |

---

## 1. Purpose

This document defines the technical design for liquibase-ui, a local, cross-platform desktop
application for operating Liquibase Open Source across multiple databases and ordered environments.
It translates the product requirements into implementable architecture, module boundaries, domain
models, persistence formats, algorithms, interfaces, security controls, test strategy, packaging,
and delivery criteria.

The specification covers the v1 P0 scope in `PRD.md`. P1 and P2 requirements are considered only
where they affect architectural extensibility.

### 1.1 Normative language

The terms **MUST**, **MUST NOT**, **SHOULD**, **SHOULD NOT**, and **MAY** are normative. A
requirement identifier such as `FR-08` refers to the corresponding requirement in `PRD.md`.

### 1.2 Design priorities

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

- Project initialization and descriptor management.
- Ordered environments and protected-environment controls.
- Logical databases and per-environment connections.
- User-supplied JDBC driver and Liquibase extension discovery.
- MySQL, PostgreSQL, MariaDB, and MongoDB support.
- Changelog parsing and browsing.
- Database status, history, SQL preview, update, promotion, DML execution, rollback, and lock
  management.
- Cross-environment deployment matrix.
- Encrypted local credentials and append-only local audit records.
- Native installers for Windows, macOS Intel/Apple Silicon, and Linux.

### 2.2 Explicitly excluded

- Web/server mode, user accounts, RBAC, and shared application state.
- CI orchestration, scheduling, and webhook processing.
- Liquibase Pro-only behavior.
- General-purpose SQL editing, schema design, and AI-generated migrations.
- Bundled database drivers or automatic artifact downloading.
- Direct writes by liquibase-ui to `DATABASECHANGELOG`,
  `DATABASECHANGELOG_DML`, or `DATABASECHANGELOGLOCK`.
- `drop-all`.

---

## 3. Architectural Decisions and Open Decisions

### 3.1 Accepted baseline decisions

| ID    | Decision                                                                                            | Rationale                                                                                                |
|-------|-----------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------|
| AD-01 | Use a Maven multi-module build.                                                                     | Strong Java module support, mature Liquibase/Spring tooling, and straightforward `jpackage` integration. |
| AD-02 | Run Spring Boot with `WebApplicationType.NONE`.                                                     | The product is a desktop process and must not expose an HTTP server.                                     |
| AD-03 | Use ports-and-adapters boundaries in `core`.                                                        | Domain and use-case logic remain independent of JavaFX, Spring, Liquibase, H2, and filesystem details.   |
| AD-04 | Invoke Liquibase in-process through a single engine adapter.                                        | Avoids CLI output parsing and confines Liquibase minor-version changes.                                  |
| AD-05 | Re-read target and predecessor database state immediately before every gate decision and execution. | Local state is never authoritative for promotion.                                                        |
| AD-06 | Use immutable operation plans with a fingerprint.                                                   | The application can detect changes between preview/confirmation and execution.                           |
| AD-07 | Use direct `java.sql.Driver.connect()` for dynamically loaded JDBC drivers.                         | Avoids `DriverManager` classloader visibility restrictions and global registration leaks.                |
| AD-08 | Use embedded H2 through JDBC for audit storage, without Spring Data JPA.                            | Audit operations are simple, explicit SQL is predictable, and startup/runtime overhead remains low.      |
| AD-09 | Use AES-256-GCM for vault entries and Argon2id for master-password key derivation.                  | Provides authenticated encryption and a memory-hard KDF.                                                 |
| AD-10 | Keep DDL and DML Liquibase scopes fully separate.                                                   | Prevents lifecycle and tracking-table contamination.                                                     |

### 3.2 Promotion mechanism decision required before M2

The PRD proposes writing a runtime Liquibase tag in a successfully updated lower environment and
then using `update-to-tag` in the next environment. A runtime tag is stored in the source
database's `DATABASECHANGELOG`; it is not automatically present in an untouched target database's
changelog history. Therefore it is not, by itself, a portable target boundary for
`update-to-tag`.

The v1 technical baseline is:

1. Compute an ordered, contiguous changeset boundary from the predecessor's live
   `DATABASECHANGELOG`.
2. Intersect that boundary with changesets pending on the target.
3. Execute exactly that prefix using Liquibase `update-count`.
4. After success, write a runtime tag to the target for rollback/audit convenience.

This satisfies the product's gate semantics without directly modifying Liquibase tables. If M0
proves that a changelog-defined tag strategy can represent the same boundary reliably across all
supported formats and engines, an ADR may replace this mechanism. The gate evaluator and executor
ports MUST keep boundary calculation separate from Liquibase command selection.

### 3.3 Decisions still open

| ID    | Decision needed                        | Default used by this specification                                                       | Deadline  |
|-------|----------------------------------------|------------------------------------------------------------------------------------------|-----------|
| OD-01 | Project boundary                       | One project maps to exactly one repository/directory.                                    | Before M1 |
| OD-02 | JDBC multi-version isolation viability | Supported through one artifact runtime per connection; validate with a spike.            | M0 exit   |
| OD-03 | Vault UX                               | Master-password vault for v1; keep a `SecretStore` port for future OS keychain adapters. | Before M1 |
| OD-04 | Liquibase version                      | Pin one tested Liquibase 4.x minor in the parent POM; no floating ranges.                | M0 start  |
| OD-05 | Audit tamper evidence                  | Append-only application behavior only; hash chaining deferred.                           | Before M2 |
| OD-06 | Sharded logical databases              | Not supported in v1; one connection per logical database per environment.                | Before M2 |

Any change to a default above requires an Architecture Decision Record under `docs/adr/`.

---

## 4. System Context

```text
                         Git-managed project directory
                      ┌──────────────────────────────┐
                      │ liquibase-ui.yaml            │
                      │ DDL and DML changelogs       │
                      └──────────────┬───────────────┘
                                     │ read/write descriptor;
                                     │ read changelogs
┌──────────────┐     UI actions      ▼
│ Desktop user │ ─────────────► liquibase-ui
└──────────────┘                 desktop process
                                     │
          ┌──────────────────────────┼───────────────────────────┐
          │                          │                           │
          ▼                          ▼                           ▼
~/.liquibase-ui/            Target databases          User-selected exports
drivers/, extensions/       MySQL/PostgreSQL/          CSV, JSON, SQL, logs
vault.enc, audit.mv.db       MariaDB/MongoDB
```

The application is a single-user process. It has no listener, remote API, telemetry client, or
background scheduler in v1.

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
├── liquibase-ui-dist/
├── docs/
│   └── adr/
├── LICENSE
├── NOTICE
├── CONTRIBUTING.md
└── PRD.md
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

liquibase-ui-dist packages liquibase-ui-app; it contains no business logic.
```

`core` MUST NOT depend on the other modules. Cyclic module dependencies are forbidden and checked
during the build.

### 5.3 `liquibase-ui-core`

Responsibilities:

- Domain value objects, aggregates, enums, and invariants.
- Use-case commands and result types.
- Promotion gate and changeset-state algorithms.
- Operation planning, confirmation policy, and plan fingerprinting.
- Ports implemented by engine and storage modules.
- Typed application errors independent of UI and vendor libraries.

Forbidden dependencies:

- JavaFX/FXML.
- Spring Web, Spring Data, Liquibase implementation classes, H2, JDBC drivers.
- Direct filesystem, environment-variable, or database access.

Spring annotations SHOULD be absent from domain types. Wiring MAY occur from `app` configuration.

### 5.4 `liquibase-ui-engine`

Responsibilities:

- Liquibase command facade and version-specific compatibility layer.
- Changelog parsing and normalized changeset discovery.
- JDBC driver and extension artifact scanning.
- Isolated artifact runtime/classloader lifecycle.
- Relational and MongoDB connection adapters.
- Status, history, preview, update, tag, rollback, validate, and lock adapters.
- Vendor exception classification.

All references to Liquibase APIs MUST remain in this module.

### 5.5 `liquibase-ui-store`

Responsibilities:

- YAML descriptor parsing, validation, migration, and atomic writes.
- Recent-project preferences.
- Encrypted credential vault.
- H2 audit schema, repository, and exports.
- Application paths and secure file permissions.

### 5.6 `liquibase-ui-app`

Responsibilities:

- JavaFX lifecycle, FXML, controllers, view models, navigation, and dialogs.
- Spring Boot composition root and configuration.
- Background executor, cancellation, progress delivery, and FX-thread dispatch.
- Localization resources and accessibility metadata.
- Presentation-specific validation and error mapping.

Controllers MUST contain no promotion, persistence, connection, or Liquibase business logic.

### 5.7 `liquibase-ui-dist`

Responsibilities:

- Runtime image generation with `jlink`.
- Platform-specific `jpackage` configuration.
- Icons, installer metadata, license/NOTICE inclusion, and signing hooks.
- Build profiles for Windows, macOS x64, macOS arm64, and Linux x64.

---

## 6. Domain Model

### 6.1 Identifiers and value objects

Identifiers MUST be stable UUIDs in configuration and audit records. Display names are mutable and
MUST NOT be used as foreign keys.

| Type                | Key fields and invariants                                |
|---------------------|----------------------------------------------------------|
| `ProjectId`         | UUID                                                     |
| `EnvironmentId`     | UUID                                                     |
| `LogicalDatabaseId` | UUID                                                     |
| `ConnectionId`      | UUID                                                     |
| `CredentialId`      | UUID; resolves only through `SecretStore`                |
| `ArtifactId`        | SHA-256 digest plus detected artifact identity           |
| `ChangesetKey`      | normalized physical/logical file path + author + id      |
| `OperationId`       | UUID generated when planning begins                      |
| `ProjectPath`       | absolute normalized path; symlinks resolved for identity |
| `EnvironmentRank`   | positive integer unique within a project                 |
| `Checksum`          | algorithm/version and canonical checksum text            |

### 6.2 Aggregates

#### Project

```text
Project
├── id
├── name
├── descriptorVersion
├── rootPath
├── environments[]
├── logicalDatabases[]
├── connections[]
└── changelogSets[]
```

Invariants:

- At least one environment is required before a connection can be added.
- Environment ranks are positive and unique.
- A logical database has at most one connection in each environment in v1.
- A connection references existing environment, logical database, credential, and artifact IDs.
- DDL and DML roots are distinct and resolve inside the project root by default.
- Project configuration contains no secret values.

#### ChangelogSet

```text
ChangelogSet
├── id
├── logicalDatabaseId
├── ddlRoot
├── dmlRoot
├── ddlTrackingTable = DATABASECHANGELOG
└── dmlTrackingTable = DATABASECHANGELOG_DML
```

The associated lock table for DML MUST also be separate to prevent one lifecycle from blocking the
other. The default is `DATABASECHANGELOGLOCK_DML`.

### 6.3 Changeset model

```text
NormalizedChangeset
├── key: ChangesetKey
├── executionIndex
├── changelogRoot: DDL | DML
├── checksum
├── contexts
├── labels
├── rollbackCapability: DEFINED | NOT_DEFINED | UNSUPPORTED
└── sourceLocation
```

`executionIndex` is derived from Liquibase-resolved include order, not lexical file order.

### 6.4 Changeset state

| State             | Meaning                                                                        |
|-------------------|--------------------------------------------------------------------------------|
| `NOT_DEPLOYED`    | Not recorded on this connection and not selected by the current operation.     |
| `PENDING`         | Not deployed and eligible for the selected operation.                          |
| `DEPLOYED`        | Matching changeset key and checksum recorded by Liquibase.                     |
| `FAILED`          | Latest audited attempt failed; database state is re-read before display.       |
| `CHECKSUM_DRIFT`  | Deployed checksum differs from the current normalized changeset checksum.      |
| `BLOCKED_BY_GATE` | Pending DDL is outside the eligible predecessor prefix or follows a gap/drift. |

Precedence when calculating a matrix cell:

1. `CHECKSUM_DRIFT`
2. `DEPLOYED`
3. `BLOCKED_BY_GATE`
4. `FAILED`
5. `PENDING`
6. `NOT_DEPLOYED`

`FAILED` is supplemental local audit information and MUST NOT replace a live deployed state.

### 6.5 Operations

```text
OperationType
  VALIDATE
  STATUS
  HISTORY
  UPDATE_DDL
  EXECUTE_DML
  ROLLBACK_TAG
  ROLLBACK_COUNT
  ROLLBACK_DATE
  TAG
  RELEASE_LOCK
```

An `OperationPlan` is immutable and contains:

- Operation ID and type.
- Project, environment, logical database, and connection IDs.
- Ordered changeset keys and checksums.
- Contexts and labels.
- Generated SQL and a SHA-256 SQL digest where applicable.
- Gate result and predecessor state digest.
- Target state digest.
- Changelog content digest.
- Driver/extension artifact digests.
- Tracking/lock table names.
- Whether preview and typed confirmation are required.
- Creation and expiration timestamps.
- Overall plan fingerprint.

Plans expire after a configurable short interval, defaulting to 15 minutes. Any relevant state or
artifact change invalidates the plan and forces a new preview.

---

## 7. Core Ports and Use Cases

### 7.1 Required ports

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

public interface DatabaseStateReader { /* status, history, checksums, lock state */

}

public interface MigrationEngine { /* preview and execute validated plans */

}

public interface ClockPort { /* deterministic timestamps */

}

public interface OsUserProvider { /* local user identity for audit */

}
```

Production implementations live outside `core`. Interfaces MUST use core-owned request/result types
and MUST NOT leak Liquibase, JDBC, MongoDB, H2, Spring, or JavaFX classes.

### 7.2 Use-case services

| Service                | Responsibilities                                                   |
|------------------------|--------------------------------------------------------------------|
| `ProjectService`       | Initialize/open/validate/save projects and reorder environments.   |
| `ConnectionService`    | Resolve artifacts/secrets, test connections, classify failures.    |
| `ChangelogService`     | Validate roots and produce normalized ordered trees.               |
| `StatusService`        | Read live status/history and compute display states.               |
| `OperationPlanner`     | Build immutable preview/execution plans.                           |
| `PromotionGateService` | Evaluate predecessor lineage, gaps, and checksums.                 |
| `ExecutionService`     | Revalidate plans, execute, tag, and append audit results.          |
| `RollbackService`      | Validate rollback capability, preview, and execute rollback plans. |
| `LockService`          | Inspect and explicitly release stale locks through Liquibase.      |
| `OverviewService`      | Build cross-environment matrix snapshots.                          |
| `AuditService`         | Query and export sanitized audit data.                             |

Mutating use cases MUST be serialized per connection with an in-process connection operation lock.
The database's Liquibase lock remains the cross-process authority.

---

## 8. Project Descriptor

### 8.1 File location and evolution

The descriptor is `<project-root>/liquibase-ui.yaml`. It is UTF-8, human-readable, secret-free, and
safe to commit. `schemaVersion` is mandatory. Unknown fields SHOULD produce a warning and be
preserved when practical; unsupported future major schema versions MUST fail to open for mutation.

Writes use: validate → write sibling temporary file → `fsync` where supported → atomic replace.
The previous valid descriptor is retained as `liquibase-ui.yaml.bak` only during recovery and MUST
not contain secrets.

### 8.2 Proposed v1 schema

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
  - id: "c593d65d-a086-423b-bdf6-eaac596b5aca"
    name: "production"
    rank: 2
    protected: true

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
    defaults:
      contexts: [ "dev" ]
      labels: [ ]
```

MongoDB uses a tagged endpoint shape:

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

The descriptor stores artifact digests and optional Maven coordinates for diagnostics only. The
application MUST NOT download those coordinates.

### 8.3 Validation

- Names: trimmed, non-empty, maximum 100 Unicode code points.
- IDs: valid UUIDs and unique by entity type.
- Rank: integer ≥ 1 and unique.
- Ports: 1–65535.
- Relative changelog paths: normalized, non-empty, and not escaping the project root.
- URL overrides and MongoDB connection strings: accepted only by the matching engine adapter.
- Duplicate logical-database/environment connection: rejected.
- Secret-like keys such as `password`, `token`, `secret`, or private key material: rejected.

Reordering ranks requires showing affected logical databases and recording user confirmation. It
does not rewrite existing database history.

---

## 9. Driver and Extension Runtime

### 9.1 Application directories

```text
~/.liquibase-ui/
├── drivers/
├── extensions/
├── vault.enc
├── audit.mv.db
├── preferences.yaml
├── logs/
└── temp/
```

The root MAY be overridden for tests and portable development through a typed application setting.
Production defaults use platform-safe Java path APIs.

### 9.2 Artifact scanning

At startup and on explicit refresh:

1. Enumerate regular `.jar` files without following directory symlink loops.
2. Reject files exceeding the configured safety limit before opening.
3. Compute SHA-256.
4. Open with `JarFile` and read manifest metadata.
5. For JDBC artifacts, read `META-INF/services/java.sql.Driver`.
6. For Liquibase extensions, inspect service descriptors and extension metadata.
7. Record status as `AVAILABLE`, `INVALID`, `INCOMPATIBLE`, or `QUARANTINED`.
8. Publish an immutable registry snapshot.

A malformed JAR affects only its own inventory entry. Scanner errors MUST not prevent startup.

### 9.3 Classloader isolation

Each distinct artifact or declared extension bundle has an `ArtifactRuntime`:

```text
Application classloader
└── IsolatedArtifactClassLoader
    ├── selected JDBC driver JAR, or
    └── selected Liquibase extension and declared dependency JARs
```

Rules:

- Vendor packages are loaded from the child runtime.
- Java platform, SLF4J API, and Liquibase API types required by extension SPIs are parent-visible.
- The thread context classloader is set to the artifact runtime only within a bounded engine call
  and restored in `finally`.
- JDBC driver instances are created through the isolated loader and invoked with
  `Driver.connect(url, properties)`.
- Drivers are not globally registered with `DriverManager`.
- Runtime handles are reference-counted. Refresh creates a new snapshot; active operations keep
  their old runtime until completion, after which unused loaders are closed.
- A connection cannot silently switch to another driver version. Missing digest references produce
  `DRIVER_MISSING`.

### 9.4 Extension compatibility

The MongoDB extension's declared/observed Liquibase compatibility MUST be checked against the
application's pinned Liquibase core version before use. Unknown compatibility requires an explicit
warning; known incompatibility blocks the operation.

Because a MongoDB extension can require multiple JARs, it is modeled as an artifact bundle, not a
single driver. All bundle members are fingerprinted in the operation plan.

### 9.5 Security boundary

Classloader isolation solves dependency collisions; it is **not a sandbox**. User-supplied JARs run
with the application's OS permissions. The driver manager UI MUST display this warning and SHOULD
show path, size, SHA-256, and signer information before first use.

---

## 10. Database Engine Abstraction

### 10.1 Engine capabilities

Each adapter declares capabilities instead of spreading engine-condition branches through use
cases:

```text
EngineCapabilities
├── supportsJdbc
├── supportsSchema
├── supportsCatalog
├── supportsRollbackByTag
├── supportsRollbackByCount
├── supportsRollbackByDate
├── supportsLockInspection
└── supportedChangeCategories
```

Initial adapters:

- `PostgresqlEngineAdapter`
- `MysqlEngineAdapter`
- `MariaDbEngineAdapter`
- `MongoDbEngineAdapter`

MySQL and MariaDB remain distinct adapter registrations even where behavior is shared.

### 10.2 Connection lifecycle

1. Resolve descriptor and artifact runtime.
2. Resolve credential only for the duration of the operation.
3. Construct vendor-specific endpoint/connection properties.
4. Open the connection using the selected adapter.
5. Create the Liquibase `Database`.
6. Configure changelog and lock table names for DDL or DML scope.
7. Execute within try-with-resources.
8. Clear secret-bearing temporary structures where feasible.
9. Close `Database`, connection, and runtime lease deterministically.

Connection pools are not used in v1; operations are discrete and driver isolation makes pooled
classloader lifecycle harder to reason about.

### 10.3 Error taxonomy

Vendor and Liquibase exceptions map to typed errors:

| Error code                | User action                                               |
|---------------------------|-----------------------------------------------------------|
| `DRIVER_MISSING`          | Install the explicitly referenced artifact.               |
| `DRIVER_INVALID`          | Replace corrupt/unsupported JAR.                          |
| `EXTENSION_INCOMPATIBLE`  | Install matching MongoDB extension version.               |
| `AUTHENTICATION_FAILED`   | Update local credentials.                                 |
| `HOST_UNREACHABLE`        | Check host, port, VPN, firewall, and DNS.                 |
| `DATABASE_NOT_FOUND`      | Correct database/catalog name.                            |
| `TLS_CONFIGURATION_ERROR` | Correct certificates or connection options.               |
| `CHANGELOG_INVALID`       | Open validation details and source location.              |
| `CHECKSUM_DRIFT`          | Restore immutable changeset or create a new changeset.    |
| `LOCKED`                  | Inspect lock holder and time.                             |
| `GATE_BLOCKED`            | Deploy/fix predecessor or use audited override.           |
| `PLAN_STALE`              | Regenerate preview and confirmation.                      |
| `EXECUTION_CANCELLED`     | Refresh status; database outcome may need reconciliation. |
| `UNEXPECTED_ENGINE_ERROR` | Export sanitized logs for diagnosis.                      |

Raw stack traces are available only in diagnostic logs and MUST be sanitized.

---

## 11. Changelog Discovery and Validation

Liquibase itself is used to parse XML, YAML, JSON, and formatted SQL and to resolve `include` and
`includeAll`. The UI does not implement an independent parser for execution semantics.

The normalized tree records:

- Resolved execution index.
- Changeset key, source location, checksum, contexts, and labels.
- Change type summaries.
- DDL/DML root.
- Rollback capability.
- Parse and validation warnings.

Before planning any mutation:

1. Resolve all includes using the project root as the controlled resource base.
2. Reject missing, duplicate, circular, or path-escaping includes.
3. Run Liquibase validation.
4. Compute a changelog digest from ordered keys and checksums.
5. Reject DDL changesets reachable from the DML root and vice versa when classification is
   unambiguous.

For formatted SQL where DDL/DML classification is ambiguous, root membership is authoritative.

---

## 12. Promotion Gate

### 12.1 Inputs

- Selected project, logical database, and target environment.
- Ordered current DDL changesets.
- Live target `DATABASECHANGELOG`.
- Live predecessor `DATABASECHANGELOG`, unless target rank is the lowest configured rank.
- Context and label filters.
- Optional typed override reason.

The predecessor is the environment with the greatest rank lower than the target rank, not
necessarily `rank - 1`. Missing predecessor connections block promotion.

### 12.2 Gate algorithm

For the lowest environment, all filtered pending DDL changesets are eligible.

For every higher environment:

```text
current = ordered, filtered DDL changesets
lowerHistory = live deployed rows in predecessor
targetHistory = live deployed rows in target

boundary = 0
blockingReason = none

for changeset in current:
    lowerRow = lowerHistory[changeset.key]

    if lowerRow is absent:
        blockingReason = GAP(changeset.key)
        break

    if lowerRow.checksum != changeset.checksum:
        blockingReason = CHECKSUM_DRIFT(changeset.key)
        break

    boundary += 1

eligible = current[0:boundary]
targetPendingEligible = eligible excluding matching rows already in targetHistory

for each deployed target row represented in current:
    if target checksum differs from current checksum:
        block with TARGET_CHECKSUM_DRIFT

mark pending current[boundary:] as BLOCKED_BY_GATE
```

Additional invariants:

- A predecessor history row with the same id/author but a different normalized path does not match.
- Changesets excluded by active contexts/labels do not create a gap for that operation.
- `runAlways` and `runOnChange` semantics require dedicated test coverage. If their repeat-execution
  behavior cannot be represented safely by the prefix algorithm, promotion blocks with an
  unsupported-semantics error in v1.
- Gate evaluation and SQL generation occur in one background planning flow.

### 12.3 Execution

1. Produce a preview for `targetPendingEligible`.
2. Require protected-environment controls where applicable.
3. Immediately before execution, re-read changelog, target, predecessor, artifacts, and lock state.
4. Recompute the plan fingerprint.
5. If it differs, return `PLAN_STALE`; do not execute.
6. Execute the exact eligible count through the engine adapter.
7. Re-read target state and verify expected keys/checksums.
8. Write a Liquibase runtime tag:
   `liquibase-ui/<logical-database-id>/<UTC timestamp>/<operation-id>`.
9. Append the final audit record.

If zero eligible pending changesets remain, execution is a no-op and does not write a tag.

### 12.4 Override

An override:

- Is unavailable for invalid changelogs, missing drivers, incompatible extensions, target checksum
  drift, or inability to read predecessor state.
- MAY bypass only `GAP` or predecessor checksum gate results according to the final security review.
- Requires a non-blank reason of 20–1,000 characters.
- Requires protected-environment typed confirmation when applicable.
- Is recorded as `GATE_OVERRIDE` with original gate evidence and affected changesets.
- Is shown permanently in the overview using audit-derived annotation.

No keyboard shortcut or configuration setting bypasses this flow.

---

## 13. DML Execution

DML uses a separate Liquibase scope:

- Changelog root: configured DML root.
- Changelog table: `DATABASECHANGELOG_DML`.
- Lock table: `DATABASECHANGELOGLOCK_DML`.
- No predecessor query and no promotion gate.

Flow:

1. Parse and validate DML changelog with selected contexts and labels.
2. Read target DML status.
3. Generate update SQL.
4. Present preview.
5. Require typed connection-name confirmation for protected environments.
6. Revalidate operation plan and execute.
7. Verify DML history and append audit result.

The application MUST inspect execution configuration before invocation and fail closed if DML would
use the DDL tracking or lock table.

---

## 14. Preview, Confirmation, and Execution Safety

### 14.1 Safety matrix

| Operation                 |      Preview required | Protected typed confirmation |                           Gate |
|---------------------------|----------------------:|-----------------------------:|-------------------------------:|
| Lowest-rank DDL update    |                   Yes |                          Yes |                             No |
| Higher-rank DDL promotion |                   Yes |                          Yes |                            Yes |
| DML execution             |                   Yes |                          Yes |                             No |
| Rollback                  |                   Yes |                          Yes | Capability/precondition checks |
| Release lock              | Lock details, not SQL |                          Yes |                             No |
| Status/history/validate   |                    No |                           No |                             No |

For unprotected environments, the user still confirms the operation after preview; typed connection
name is not required.

### 14.2 Preview contract

The preview screen shows:

- Project, environment, connection, logical database, and engine.
- Operation and ordered changesets.
- Exact generated SQL where Liquibase provides it.
- Contexts, labels, tracking table, driver, and extension versions.
- Warnings, rollback availability, gate result, and override status.
- Copy and save actions.

Opening a preview records UI state only; it does not create an execution audit record. The generated
SQL is included in the final success/failure/cancelled audit entry.

### 14.3 Time-of-check/time-of-use protection

An execution button submits an operation ID, plan fingerprint, and confirmation payload. The
execution service reconstructs all safety-relevant inputs. A mismatch yields `PLAN_STALE` and
requires a new preview. UI state alone can never authorize execution.

### 14.4 Cancellation

Cancellation is cooperative. The UI MUST explain that interrupting a client does not guarantee
server-side rollback. After cancellation or connection loss:

- Mark audit outcome `CANCELLED` or `UNKNOWN`, as evidence permits.
- Refresh Liquibase history and lock status.
- Never claim rollback unless verified.

---

## 15. Rollback

Supported selectors are tag, count, and UTC instant, subject to adapter capabilities.

Planning:

1. Read live deployment history.
2. Resolve the exact changesets that the rollback would affect.
3. Determine rollback capability for every changeset.
4. Block if any required rollback is undefined or unsupported.
5. Generate rollback SQL.
6. Require preview and confirmation.

Execution uses only Liquibase rollback APIs. Runtime tags written after successful operations are
available as convenient rollback boundaries, but the UI MUST display the resolved affected
changesets before use.

For MongoDB, capability detection is per changeset/change type. The UI MUST not infer rollback
support merely because the command exists.

---

## 16. Lock Management

The lock screen reads lock state through Liquibase-supported APIs and displays:

- Scope: DDL or DML.
- Connection and table.
- Locked status, grant time, and holder.
- Last operation evidence when locally available.

Release is enabled only when a lock is present. It requires explicit confirmation, typed connection
name on protected environments, and an audit record. The application invokes Liquibase's release
lock operation and then verifies the unlocked state; it never updates the lock row directly.

---

## 17. Cross-Environment Overview

### 17.1 Snapshot construction

For one logical database:

1. Parse the current ordered changelog once.
2. Read live history from each configured connection concurrently with a bounded concurrency limit.
3. Compute checksums and gate boundaries.
4. Merge latest relevant local failure/override annotations.
5. Produce an immutable matrix snapshot.

Partial failure is allowed for display: an unreachable environment column shows `UNAVAILABLE`
metadata while other columns render. Execution remains unavailable for that connection.

### 17.2 UI performance

- Use a virtualized JavaFX control; do not create one node per matrix cell for the full dataset.
- Page/model calculations run off the FX thread.
- Batch UI updates rather than calling `Platform.runLater` per cell.
- Target at least 1,000 changesets × 10 environments without UI-thread stalls.
- State uses icon, text label, accessible description, and color.

Clicking a deployed cell shows the corresponding normalized Liquibase history row plus sanitized
local audit annotations.

---

## 18. Credential Vault

### 18.1 File format

`vault.enc` is a versioned binary or canonical structured container:

```text
header:
  magic
  formatVersion
  kdf = ARGON2ID
  kdfParameters
  randomSalt
entries:
  credentialId
  randomNonce
  ciphertext
  authenticationTag
```

Each entry is encrypted independently with AES-256-GCM. Associated authenticated data includes the
format version and credential ID to prevent entry substitution.

### 18.2 Key lifecycle

- Derive a 256-bit key from the master password using Argon2id.
- Tune memory/time parameters during M1 against supported minimum hardware; store parameters in the
  file for future migration.
- Keep the derived key only in memory while unlocked.
- Auto-lock after configurable inactivity and always on application exit.
- Never convert secrets to `String` where avoidable; use mutable character/byte containers and clear
  them after use.
- Failed unlocks reveal no distinction between wrong password and corrupted authentication data.
- No password recovery is possible in v1; this is stated during setup.

### 18.3 Filesystem controls

On POSIX, create vault and audit files with owner-only permissions where supported. On Windows, use
owner-restricted ACLs where practical. Failure to enforce secure permissions produces a prominent
warning before saving secrets.

Secrets MUST be redacted from exceptions, application logs, SQL previews, audit exports, clipboard
diagnostics, and YAML. JDBC URLs and MongoDB connection strings are sanitized for embedded
credentials before display or persistence.

---

## 19. Audit Log

### 19.1 Storage

Audit data is stored in embedded H2 at `~/.liquibase-ui/audit.mv.db`. Flyway is unnecessary; the
store module maintains a small explicit `schema_version` table and ordered migrations.

Core table:

```sql
audit_event
( event_id UUID PRIMARY KEY,
    operation_id UUID NOT NULL,
    event_sequence INT NOT NULL,
    event_type VARCHAR NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    os_user VARCHAR NOT NULL,
    project_id UUID NOT NULL,
    project_name VARCHAR NOT NULL,
    environment_id UUID NOT NULL,
    environment_name VARCHAR NOT NULL,
    connection_id UUID NOT NULL,
    connection_name VARCHAR NOT NULL,
    logical_database_id UUID NOT NULL,
    operation_type VARCHAR NOT NULL,
    changesets_json CLOB,
    generated_sql CLOB,
    sql_sha256 VARCHAR,
    outcome VARCHAR,
    error_code VARCHAR,
    sanitized_error CLOB,
    gate_evidence_json CLOB,
    override_reason CLOB,
    driver_sha256 VARCHAR,
    extension_sha256_json CLOB,
    application_version VARCHAR NOT NULL,
    duration_ms BIGINT,
    UNIQUE (operation_id, event_sequence))
```

An operation writes `OPERATION_STARTED` before database mutation and exactly one terminal event when
the process remains able to do so. Query projections combine those immutable events into one
operation history row. An operation with no terminal event is displayed as `UNKNOWN` after restart.
Additional tables MAY normalize searchable changesets, but stored events are immutable.

### 19.2 Append-only behavior

- Repository API exposes insert and query, not update/delete.
- Start and terminal events are separate inserts in independent local transactions. The
  `OPERATION_STARTED` insert MUST commit before invoking Liquibase.
- Retention deletion is not exposed in v1.
- Direct file modification by the OS user is outside the v1 threat model; the UI must describe the
  log as local audit history, not tamper-proof evidence.

### 19.3 Outcomes

Event types include `OPERATION_STARTED`, `OPERATION_SUCCEEDED`, `OPERATION_FAILED`,
`OPERATION_CANCELLED`, `GATE_BLOCKED`, `GATE_OVERRIDE`, and `LOCK_RELEASED`. `UNKNOWN` is a query
projection for a started operation without a terminal event; it is not written retroactively.

Blocked previews MAY be audited without generated SQL when execution was attempted. Read-only
status/history refreshes are not audited.

### 19.4 Export

CSV and JSON exports:

- Use deterministic UTF-8 output and UTC ISO-8601 timestamps.
- Escape spreadsheet formula prefixes in CSV.
- Exclude secrets and sanitized URL parameters.
- Include a schema version and export timestamp.
- Preserve full SQL only after a redaction pass.

---

## 20. Desktop Application Design

### 20.1 Startup

1. JavaFX launcher starts.
2. Start Spring with `WebApplicationType.NONE`.
3. Validate application directories.
4. Initialize audit schema and preferences.
5. Scan artifacts in the background.
6. Load the start screen and recent projects.
7. Close Spring context and executors from `Application.stop()`.

Startup work needed for the first frame MUST stay within the 5-second cold-start target. Artifact
scanning and database access MUST not block first rendering.

### 20.2 FXML and dependency injection

- Controllers are Spring beans with constructor injection.
- `FXMLLoader` resolves controllers through `ApplicationContext::getBean`.
- Controllers bind to view models and dispatch use-case commands.
- Views reference externalized resource bundles from day one.

### 20.3 Concurrency

Use a bounded Spring-managed executor sized from available processors and capped to avoid opening
excess database connections. All engine/store I/O runs on background threads.

Rules:

- JavaFX properties and controls are touched only on the FX Application Thread.
- Progress events are throttled before dispatch to the FX thread.
- Each task has cancellation and terminal-state handling.
- Uncaught background exceptions map to typed UI errors and sanitized logs.
- Parallel overview reads use structured task ownership and a bounded fan-out.

### 20.4 Navigation

Primary views:

1. Start/recent projects.
2. Project overview.
3. Environments and logical databases.
4. Connections.
5. Driver and extension inventory.
6. Changelog browser.
7. Connection status/history.
8. Cross-environment matrix.
9. Operation preview and execution progress.
10. Rollback.
11. Lock management.
12. Audit log.
13. Settings/vault.

Protected environments have a persistent banner and icon; color alone is insufficient.

### 20.5 Accessibility and localization

- Every control has accessible text and keyboard focus order.
- Primary flows are fully keyboard operable.
- State icons include text alternatives.
- Dialog focus is trapped and restored appropriately.
- Strings reside in resource bundles; English is the v1 locale.
- Dates/numbers display in user locale while persisted/exported values remain canonical.

---

## 21. Logging and Diagnostics

Use SLF4J with Logback and rolling local files under `~/.liquibase-ui/logs/`.

Log categories:

- Application lifecycle.
- Artifact scanning and compatibility.
- Project validation.
- Liquibase execution output correlated by operation ID.
- UI task failures.

Controls:

- Default level `INFO`; diagnostic mode is user-enabled.
- Credentials, tokens, password properties, URL user-info, and configured sensitive query
  parameters are redacted by a central sanitizer.
- SQL is not written to general logs by default; it is stored in the protected local audit record
  and shown in the operation view.
- A bug-report export includes versions, sanitized logs, descriptor with credential references
  removed, artifact inventory, and explicit user review before saving.
- No telemetry or external upload exists in v1.

---

## 22. Security Model

### 22.1 Assets

- Database credentials.
- Generated SQL and potentially sensitive DML.
- Project configuration and repository content.
- Audit records.
- Database integrity and migration ordering.

### 22.2 Trust boundaries

- Project repositories may contain untrusted changelog content.
- Driver/extension JARs are executable third-party code and fully trusted only after user selection.
- Databases and networks can be unavailable or malicious.
- Local users with filesystem access are outside a strong multi-user isolation model.

### 22.3 Required controls

- Authenticated encryption for secrets.
- No secrets in committed configuration or diagnostics.
- Immutable plan/fingerprint and immediate pre-execution revalidation.
- Mandatory preview for every mutation.
- Stronger confirmation for protected targets.
- Parameter-safe audit queries and exports.
- Safe YAML loading with arbitrary object construction disabled and aliases/size bounded.
- ZIP/JAR scanning limits.
- Path normalization and project-root containment checks.
- Dependency vulnerability and license checks in CI.
- Signed release artifacts where platform infrastructure is available.

### 22.4 Non-goals of the security model

- Sandboxing malicious JDBC/extension JARs.
- Protection against an administrator or same OS user modifying local files.
- Multi-user authorization.
- Network secret management beyond the local vault.

A dedicated threat model MUST be completed before M1 exits and revisited for MongoDB in M3.

---

## 23. Performance and Resource Requirements

| Scenario                          |                          Target | Measurement                              |
|-----------------------------------|--------------------------------:|------------------------------------------|
| Cold start to usable start screen |                           ≤ 5 s | Clean process, drivers scan asynchronous |
| Status refresh, 1,000 changesets  | ≤ 3 s excluding network latency | Tested local database                    |
| Matrix interaction, 500+ rows     |      No visible freeze > 100 ms | JavaFX pulse/flight recording            |
| Preview generation                |  Progress visible within 500 ms | Representative changelog                 |
| Memory at idle                    |          Establish budget in M0 | Platform matrix                          |

Implementation guidance:

- Cache parsed display models by project file digest, but never use cache for gate authority.
- Invalidate cache via explicit refresh and filesystem watch hints; verify by digest before use.
- Bound overview concurrency and artifact hashing.
- Stream audit exports rather than loading all records.
- Load generated SQL into a virtualized/text component suitable for large content.

---

## 24. Build and Dependency Management

### 24.1 Parent build

The parent POM centralizes:

- Java release 25.
- Spring Boot, JavaFX, Liquibase, H2, YAML, cryptography, JUnit, Testcontainers, and logging
  versions.
- Compiler warnings and reproducible build settings.
- Surefire/Failsafe separation.
- JaCoCo coverage aggregation.
- Static analysis, formatting, dependency convergence, vulnerability, and license checks.

No dependency uses dynamic version ranges. Renovation of Liquibase or JavaFX requires compatibility
tests and an ADR when behavior changes.

### 24.2 JPMS

The initial implementation MAY use the classpath to reduce JavaFX/Spring/Liquibase reflective-access
risk. `jlink` can build from automatic modules where supported. A move to strict JPMS descriptors
is deferred until the dynamic extension spike confirms required package openness.

### 24.3 Reproducibility

- Maven Wrapper is committed.
- CI builds from a clean checkout.
- Build timestamp normalization and deterministic archive ordering are enabled where plugins
  support them.
- Release artifacts include checksums and an SBOM.

---

## 25. Testing Strategy

### 25.1 Test layers

#### Unit tests

- Domain invariants and descriptor validation.
- Promotion prefix, gap, context/label, rank, and checksum algorithms.
- Plan fingerprint and staleness.
- Confirmation policy.
- Error classification and redaction.
- Vault encryption round trips and authentication failures.

`core` unit tests use no Spring context.

#### Contract tests

Every engine adapter runs a shared contract suite for:

- Connect/test connection.
- Parse/validate/status/history.
- DDL and DML tracking-table separation.
- Preview/update/tag/rollback capability.
- Lock inspection/release.
- Exception mapping.

#### Integration tests

Use Testcontainers for supported database versions where licensing and CI permit:

- PostgreSQL 13 and current tested release.
- MySQL 5.7 and 8.x.
- MariaDB supported baseline/current.
- MongoDB versions supported by the pinned extension.

Drivers and extensions are mounted as test artifacts and loaded through the production isolated
classloader path.

#### Desktop tests

- JavaFX controller/view-model tests with TestFX or an equivalent maintained tool.
- Keyboard navigation and accessible labels.
- Protected confirmation and stale-plan behavior.
- Virtualized matrix performance.

#### Packaging smoke tests

On each target OS:

- Install/uninstall.
- Launch with no Java and no drivers.
- Open a sample project.
- Add a user-supplied test driver.
- Test connection and perform a preview.

### 25.2 Critical promotion test matrix

At minimum:

- Lowest environment has no gate.
- Fully deployed predecessor permits target prefix.
- First missing predecessor changeset blocks itself and all following changesets.
- Predecessor checksum drift blocks at exact changeset.
- Target checksum drift always blocks.
- Target already contains part of eligible prefix.
- Non-consecutive ranks choose nearest lower rank.
- Missing predecessor connection blocks.
- Contexts/labels alter operation-specific prefix predictably.
- Include order, duplicate IDs in different paths, `runAlways`, and `runOnChange`.
- State changes after preview produce `PLAN_STALE`.
- Override reason and evidence are persisted.
- DML does not query predecessor and never touches DDL tables.

### 25.3 Coverage and quality gates

- `core`: ≥ 90% line and ≥ 85% branch coverage.
- Overall: ≥ 80% line and ≥ 70% branch coverage.
- All promotion and secret-handling branches require direct tests regardless of aggregate coverage.
- Zero known critical/high vulnerabilities in shipped runtime dependencies unless explicitly
  accepted with an ADR and mitigation.
- Static analysis has no blocker/critical findings.

Coverage is a release signal, not a substitute for integration and mutation-path testing.

---

## 26. CI/CD and Release

### 26.1 Pull request pipeline

1. Validate formatting and license headers.
2. Compile all modules on Java 25.
3. Run unit and architecture tests.
4. Run integration tests on Linux.
5. Run static analysis, dependency convergence, vulnerability, and license checks.
6. Publish test and coverage reports.

### 26.2 Main/nightly pipeline

- Full database/version compatibility matrix.
- JavaFX UI smoke tests.
- Installer build smoke tests.
- Performance regression scenarios.

### 26.3 Tagged release pipeline

Use an OS/architecture matrix:

- Windows x64.
- macOS x64.
- macOS arm64.
- Linux x64.

Each job builds a native installer with bundled runtime, adds `LICENSE`/`NOTICE`, generates SHA-256
checksums and an SBOM, and applies platform signing/notarization when credentials are configured.
No JDBC drivers or MongoDB extension artifacts are packaged.

Release notes MUST state that the application is an unofficial community project and is not
endorsed by Liquibase Inc.

---

## 27. Failure Recovery

| Failure                              | Required behavior                                                                                                                      |
|--------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------|
| Application crashes during execution | On restart, show incomplete audit operation; refresh history and lock before any claim about outcome.                                  |
| Database connection drops            | Mark outcome unknown unless Liquibase provides definitive failure; force refresh.                                                      |
| Stale Liquibase lock                 | Guide user to lock details and explicit audited release.                                                                               |
| Corrupt descriptor                   | Open read-only recovery view, identify validation location, and offer last valid backup if available.                                  |
| Corrupt vault                        | Do not overwrite automatically; allow backup/export of encrypted file and credential reset.                                            |
| Corrupt audit DB                     | Preserve file, start no mutating operation until audit availability is restored or user explicitly chooses a documented recovery mode. |
| Driver removed during use            | Existing runtime lease completes; subsequent operations report missing digest.                                                         |
| Artifact refresh during preview      | Plan becomes stale and must be regenerated.                                                                                            |
| Partial matrix refresh               | Render successful columns and identify unavailable columns.                                                                            |

Database mutation MUST fail closed when audit persistence is unavailable because FR-13 requires
every execution to be recorded.

---

## 28. Delivery Plan and Technical Exit Criteria

### M0 — Risk spikes

- Prove MySQL, PostgreSQL, and MariaDB driver versions can coexist in isolated runtimes.
- Prove direct `Driver.connect()` and deterministic cleanup.
- Prove Spring Boot/JavaFX lifecycle and background in-process Liquibase update.
- Decide and document pinned Liquibase minor.
- Validate `update-count` promotion boundary and runtime tag behavior.
- Establish startup and memory baselines.

Exit: hardcoded GUI execution succeeds with dropped-in JARs and no global driver registration.

### M1 — Single environment

- Modules/build skeleton and architecture tests.
- Descriptor, project UI, relational connections, registry, changelog browser.
- Status/history, preview/update, and vault.
- Audit start/final event foundation even if full audit UI lands in M2.

Exit: one relational database can be safely operated end-to-end with no secret leakage.

### M2 — Multi-environment

- Environment ordering and connection lineage.
- Promotion gate, immutable plans, overrides, DML separation.
- Matrix, full audit UI, and exports.

Exit: all critical promotion test cases pass against at least PostgreSQL and one MySQL-family
engine.

### M3 — MongoDB, rollback, and locks

- Extension bundle runtime and compatibility validation.
- Capability-driven MongoDB adapter.
- Rollback planning/execution and lock management.

Exit: supported MongoDB operations follow the same safety/audit contracts and limitations are
accurately displayed.

### M4 — Distribution

- Cross-platform installers, signing hooks, SBOM, NOTICE, documentation, and clean-machine tests.
- Accessibility and performance release gates.

Exit: a new user on each target platform installs without Java, adds a driver, and completes a first
migration in under 10 minutes.

---

## 29. Requirements Traceability

| Requirement                     | Primary technical sections | Verification                             |
|---------------------------------|----------------------------|------------------------------------------|
| FR-01 Project management        | 6, 8, 20                   | Unit + UI integration                    |
| FR-02 Environments              | 6, 8, 12                   | Unit + UI integration                    |
| FR-03 Connections               | 6, 8, 10                   | Adapter contract tests                   |
| FR-04 Driver/extension registry | 9                          | Isolation spike + integration            |
| FR-05 Changelog browsing        | 11, 20                     | Format fixtures + UI tests               |
| FR-06 Status/history            | 7, 10, 17                  | Adapter contract + performance           |
| FR-07 SQL preview               | 14                         | Integration + protected-flow UI          |
| FR-08 DDL gate                  | 12                         | Critical promotion matrix                |
| FR-09 DML                       | 13                         | Table-isolation integration              |
| FR-10 Rollback                  | 15                         | Capability contract tests                |
| FR-11 Overview                  | 17                         | Integration + virtualization performance |
| FR-12 Credentials               | 18, 22                     | Crypto, permissions, redaction tests     |
| FR-13 Audit                     | 19, 27                     | Store integration + crash simulation     |
| FR-14 Locks                     | 16                         | Engine integration                       |
| FR-15 Distribution              | 24, 26                     | Per-platform clean-machine smoke         |
| NFR Performance                 | 17, 20, 23                 | Benchmarks/JFR                           |
| NFR Safety                      | 12–16, 22                  | Negative-path integration                |
| NFR Accessibility               | 20                         | Keyboard/accessibility audit             |
| NFR Portability                 | 8, 18, 26                  | OS build matrix                          |
| NFR Privacy                     | 21, 22                     | Network inspection + code review         |

---

## 30. Definition of Done for v1

v1 is technically complete only when:

- All P0 acceptance criteria in `PRD.md` have automated or documented manual verification.
- The promotion gate has no known bypass through the UI or use-case layer.
- Preview-to-execution staleness is enforced server-side within the local process, not only by UI.
- DDL and DML histories and locks are demonstrably separate.
- Supported engines pass the published compatibility matrix.
- Secrets are absent from descriptor, logs, audit exports, crash reports, and test snapshots.
- All database/Liquibase work is off the JavaFX Application Thread.
- Installers pass clean-machine smoke tests on all target platforms.
- License, NOTICE, trademark disclaimer, SBOM, checksums, and contribution files ship.
- Blocking open decisions are resolved in ADRs.

---

## Appendix A — Proposed Package Structure

```text
io.github.liquibaseui.core
├── domain
│   ├── project
│   ├── changelog
│   ├── connection
│   ├── operation
│   └── promotion
├── port
├── service
└── error

io.github.liquibaseui.engine
├── liquibase
├── artifact
├── jdbc
├── mongodb
└── error

io.github.liquibaseui.store
├── project
├── vault
├── audit
├── preferences
└── path

io.github.liquibaseui.app
├── bootstrap
├── config
├── navigation
├── task
├── view
├── viewmodel
└── i18n
```

The final reverse-DNS namespace MUST be selected before implementation and used consistently.

## Appendix B — Architecture Enforcement

Automated architecture tests SHOULD enforce:

- `core` has no dependency on JavaFX, Spring, Liquibase, H2, or store/engine/app packages.
- UI controllers call use-case services rather than engine/store adapters.
- Liquibase types do not leave `engine`.
- Secret values do not appear in descriptor DTOs or audit export DTOs.
- Engine-specific implementations are registered through capabilities and adapters.
- No direct SQL targets Liquibase-owned tracking or lock tables.

## Appendix C — Follow-up ADRs

1. ADR-001: Promotion boundary command (`update-count` versus changelog-defined tag).
2. ADR-002: Driver/extension classloader delegation and lifecycle.
3. ADR-003: Master-password vault versus native OS keychains.
4. ADR-004: Pinned Liquibase and MongoDB extension compatibility policy.
5. ADR-005: Audit event model and optional hash chaining.
6. ADR-006: JPMS/classpath strategy for packaged runtime.
