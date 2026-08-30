# Technical Specification — liquibase-ui (v2 / M2)

| Field             | Value                                             |
|-------------------|---------------------------------------------------|
| Version           | docs/v2 — M2 multi-environment and promotion gate |
| Builds on         | [docs/v1/TECH.md](../v1/TECH.md)                  |
| Source PRD        | [PRD.md](./PRD.md)                                |
| Runtime           | Java 25 LTS                                       |
| Application stack | Spring Boot 4.x, JavaFX 25 LTS, Liquibase OSS 4.x |

### Scope (this version)

Promotion gate, immutable operation plans, DML separation, cross-environment matrix, full audit UI
and export, protected-environment controls, environment reorder UX.

### Inherited constraints

All [v1 TECH](./TECH.md) constraints plus AD-05, AD-06, AD-10 below.

---

## 1. Additional architectural decisions

| ID    | Decision                                                                                            | Rationale                                                  |
|-------|-----------------------------------------------------------------------------------------------------|------------------------------------------------------------|
| AD-05 | Re-read target and predecessor database state immediately before every gate decision and execution. | Local state is never authoritative for promotion.          |
| AD-06 | Use immutable operation plans with a fingerprint.                                                   | Detect changes between preview/confirmation and execution. |
| AD-10 | Keep DDL and DML Liquibase scopes fully separate.                                                   | Prevents lifecycle and tracking-table contamination.       |

### 1.1 Promotion mechanism (baseline before M2)

The PRD proposes tag-based promotion via `update-to-tag`. Runtime tags are not portable target
boundaries across untouched databases. **v1 technical baseline:**

1. Compute contiguous changeset boundary from predecessor's live `DATABASECHANGELOG`.
2. Intersect with changesets pending on target.
3. Execute exactly that prefix using Liquibase `update-count`.
4. After success, write runtime tag on target for rollback/audit convenience.

Gate evaluator and executor ports MUST keep boundary calculation separate from Liquibase command
selection. See ADR-001 in [docs/adr/](../adr/).

### 1.2 Open decisions (defaults)

| ID    | Decision                  | Default                                             | Deadline  |
|-------|---------------------------|-----------------------------------------------------|-----------|
| OD-05 | Audit tamper evidence     | Append-only; hash chaining deferred                 | Before M2 |
| OD-06 | Sharded logical databases | One connection per logical database per environment | Before M2 |

---

## 2. Domain model additions

### 2.1 Changeset state (full)

| State             | Meaning                                                                    |
|-------------------|----------------------------------------------------------------------------|
| `NOT_DEPLOYED`    | Not recorded on this connection and not selected by the current operation. |
| `PENDING`         | Not deployed and eligible for the selected operation.                      |
| `DEPLOYED`        | Matching changeset key and checksum recorded by Liquibase.                 |
| `FAILED`          | Latest audited attempt failed; database state is re-read before display.   |
| `CHECKSUM_DRIFT`  | Deployed checksum differs from current normalized changeset checksum.      |
| `BLOCKED_BY_GATE` | Pending DDL outside eligible predecessor prefix or follows gap/drift.      |

Matrix cell precedence: `CHECKSUM_DRIFT` → `DEPLOYED` → `BLOCKED_BY_GATE` → `FAILED` → `PENDING` →
`NOT_DEPLOYED`.

### 2.2 ChangelogSet lock tables

```text
ChangelogSet
├── ddlTrackingTable = DATABASECHANGELOG
├── dmlTrackingTable = DATABASECHANGELOG_DML
└── dmlLockTable = DATABASECHANGELOGLOCK_DML   # default
```

### 2.3 OperationPlan (immutable)

Contains: operation ID/type, project/environment/connection IDs, ordered changeset keys and
checksums, contexts/labels, generated SQL + digest, gate result + predecessor digest, target digest,
changelog digest, artifact digests, tracking/lock table names, preview/confirmation flags,
timestamps, **plan fingerprint**.

Plans expire after 15 minutes (configurable). State or artifact change → `PLAN_STALE`.

### 2.4 Additional services

| Service                | Responsibilities                                   |
|------------------------|----------------------------------------------------|
| `PromotionGateService` | Evaluate predecessor lineage, gaps, and checksums. |
| `OverviewService`      | Build cross-environment matrix snapshots.          |
| `AuditService`         | Query and export sanitized audit data.             |

Extend `ExecutionService` for gated DDL, DML, and override flows.

---

## 3. Promotion gate

### 3.1 Inputs

- Selected project, logical database, target environment.
- Ordered current DDL changesets.
- Live target and predecessor `DATABASECHANGELOG` (unless target is lowest rank).
- Context/label filters; optional override reason.

Predecessor = environment with greatest rank lower than target (not necessarily `rank - 1`).

### 3.2 Gate algorithm

For lowest environment: all filtered pending DDL eligible.

For higher environments:

```text
current = ordered, filtered DDL changesets
lowerHistory = live deployed rows in predecessor
targetHistory = live deployed rows in target

boundary = 0
for changeset in current:
    lowerRow = lowerHistory[changeset.key]
    if lowerRow is absent:
        blockingReason = GAP(changeset.key); break
    if lowerRow.checksum != changeset.checksum:
        blockingReason = CHECKSUM_DRIFT(changeset.key); break
    boundary += 1

eligible = current[0:boundary]
targetPendingEligible = eligible excluding rows already in targetHistory

for each deployed target row in current:
    if target checksum != current checksum:
        block TARGET_CHECKSUM_DRIFT

mark current[boundary:] as BLOCKED_BY_GATE
```

Additional invariants:

- Path-normalized changeset key matching required.
- Context/label exclusions do not create gaps for that operation.
- `runAlways` / `runOnChange` — block with unsupported-semantics error if prefix algorithm unsafe.

### 3.3 Execution

1. Preview for `targetPendingEligible`.
2. Protected-environment controls if applicable.
3. Re-read changelog, target, predecessor, artifacts, lock state.
4. Recompute fingerprint; mismatch → `PLAN_STALE`.
5. Execute eligible count via engine (`update-count`).
6. Verify target state; write runtime tag:
   `liquibase-ui/<logical-database-id>/<UTC timestamp>/<operation-id>`.
7. Append audit record.

Zero eligible pending → no-op, no tag.

### 3.4 Override

- Unavailable for invalid changelog, missing driver, target checksum drift, unreadable predecessor.
- MAY bypass only `GAP` or predecessor checksum results (per security review).
- Reason: 20–1,000 characters; protected typed confirmation when applicable.
- Recorded as `GATE_OVERRIDE` with gate evidence; shown permanently in overview.

No keyboard shortcut or config bypass.

---

## 4. DML execution

Separate Liquibase scope:

- Root: configured DML root.
- Tables: `DATABASECHANGELOG_DML`, `DATABASECHANGELOGLOCK_DML`.
- No predecessor query; no promotion gate.

Flow: parse DML → read status → generate SQL → preview → protected confirmation → revalidate plan
→ execute → verify history → audit.

Fail closed if DML would use DDL tracking/lock tables.

---

## 5. Preview, confirmation, and safety matrix

| Operation                 | Preview | Protected typed confirmation | Gate |
|---------------------------|--------:|-----------------------------:|-----:|
| Lowest-rank DDL update    |     Yes |                          Yes |   No |
| Higher-rank DDL promotion |     Yes |                          Yes |  Yes |
| DML execution             |     Yes |                          Yes |   No |

Unprotected environments: confirm after preview; typed connection name not required.

Execution submits operation ID + plan fingerprint + confirmation payload. UI state alone cannot
authorize execution.

Cancellation: cooperative; mark `CANCELLED` or `UNKNOWN`; refresh history; never claim rollback
unless verified.

---

## 6. Cross-environment overview

### 6.1 Snapshot construction

For one logical database:

1. Parse ordered changelog once.
2. Read live history from each connection concurrently (bounded limit).
3. Compute checksums and gate boundaries.
4. Merge failure/override annotations from audit.
5. Immutable matrix snapshot.

Unreachable column → `UNAVAILABLE`; other columns still render.

### 6.2 UI performance

- Virtualized JavaFX control.
- Calculations off FX thread; batched `runLater`.
- Target: 1,000 changesets × 10 environments without stalls.
- Icon + text label + accessible description + color.

Cell click → Liquibase history row + sanitized audit annotations.

---

## 7. Audit log (full)

### 7.1 Schema

Embedded H2 at `~/.liquibase-ui/audit.mv.db`.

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

`OPERATION_STARTED` MUST commit before Liquibase. Append-only API (insert + query).

Event types: `OPERATION_STARTED`, `OPERATION_SUCCEEDED`, `OPERATION_FAILED`,
`OPERATION_CANCELLED`, `GATE_BLOCKED`, `GATE_OVERRIDE`. `UNKNOWN` = query projection for missing
terminal event after restart.

### 7.2 Export

CSV and JSON: UTF-8, UTC ISO-8601, formula-prefix escaping, no secrets, schema version + export
timestamp, SQL after redaction pass.

### 7.3 UI

Primary navigation adds: cross-environment matrix, audit log view.

Database mutation MUST fail closed when audit persistence unavailable (FR-13).

---

## 8. Desktop additions

### 8.1 Navigation (v2 views added)

- Environments and logical databases.
- Cross-environment matrix.
- Audit log.

Protected environments: persistent banner + icon (not color alone).

Environment reorder: warn if promotion history affected; record user confirmation.

---

## 9. Failure recovery (v2)

| Failure                         | Behavior                                                            |
|---------------------------------|---------------------------------------------------------------------|
| Crash during execution          | On restart, show incomplete audit op; refresh history before claims |
| Partial matrix refresh          | Render successful columns; mark unavailable columns                 |
| Artifact refresh during preview | Plan stale; regenerate preview                                      |
| Corrupt audit DB                | No mutating ops until restored or explicit recovery mode            |

---

## 10. Testing (v2)

### 10.1 Critical promotion test matrix

- Lowest environment has no gate.
- Fully deployed predecessor permits target prefix.
- First missing predecessor changeset blocks itself and followers.
- Predecessor checksum drift blocks at exact changeset.
- Target checksum drift always blocks.
- Target already contains part of eligible prefix.
- Non-consecutive ranks choose nearest lower rank.
- Missing predecessor connection blocks.
- Contexts/labels alter prefix predictably.
- Include order, duplicate IDs, `runAlways`, `runOnChange`.
- Preview state change → `PLAN_STALE`.
- Override reason and evidence persisted.
- DML never queries predecessor; never touches DDL tables.

### 10.2 Coverage

Promotion and secret-handling branches require direct tests. `core` ≥ 90% line coverage target
unchanged from full spec.

---

## 11. Requirements traceability (v2)

| Requirement        | Sections | Verification                         |
|--------------------|----------|--------------------------------------|
| FR-02 Environments | 2, 8     | Unit + UI integration                |
| FR-08 DDL gate     | 3        | Critical promotion matrix            |
| FR-09 DML          | 4        | Table-isolation integration          |
| FR-11 Overview     | 6        | Integration + virtualization perf    |
| FR-13 Audit        | 7, 9     | Store integration + crash simulation |

---

## 12. M2 exit criteria

All critical promotion test cases pass against at least PostgreSQL and one MySQL-family engine.
DML runs ungated with separate tracking. Audit UI and export operational.
