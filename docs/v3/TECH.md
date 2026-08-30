# Technical Specification — liquibase-ui (v3 / M3)

| Field      | Value                                 |
|------------|---------------------------------------|
| Version    | docs/v3 — M3 MongoDB, rollback, locks |
| Builds on  | [docs/v2/TECH.md](../v2/TECH.md)      |
| Source PRD | [PRD.md](./PRD.md)                    |

### Scope

MongoDB extension bundles, `MongoDbEngineAdapter`, rollback planning/execution, lock management,
MongoDB threat-model revisit.

### Inherited constraints

All prior TECH versions; promotion and audit contracts from v2 apply to MongoDB operations.

---

## 1. Extension compatibility

### 1.1 Artifact bundles

MongoDB requires multiple JARs (extension + driver). Modeled as **artifact bundle**, not single
driver. All bundle members fingerprinted in operation plan.

At load time: extension's declared Liquibase compatibility MUST match pinned core version. Known
incompatibility blocks operation; unknown compatibility → explicit warning.

### 1.2 Descriptor shape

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

## 2. MongoDbEngineAdapter

Add to engine capabilities model:

```text
EngineCapabilities
├── supportsJdbc = false
├── supportsRollbackByTag / ByCount / ByDate  (per adapter truth)
├── supportsLockInspection
└── supportedChangeCategories
```

Capability-driven UI — do not infer rollback support from command existence alone.

Connection lifecycle same as relational (§10 v1) with MongoDB endpoint and extension bundle runtime.

Error code `EXTENSION_INCOMPATIBLE` — install matching MongoDB extension version.

---

## 3. Rollback

Supported selectors: tag, count, UTC instant (subject to adapter capabilities).

Planning:

1. Read live deployment history.
2. Resolve exact changesets rollback would affect.
3. Determine rollback capability per changeset.
4. Block if any required rollback undefined or unsupported.
5. Generate rollback SQL; require preview and confirmation.

Execution: Liquibase rollback APIs only. Runtime tags from successful operations are convenient
boundaries; UI MUST show resolved affected changesets before use.

MongoDB: per-changeset/change-type capability detection.

Add `RollbackService` responsibilities (see v1 service table); navigation adds Rollback view.

Safety matrix row (from v2):

| Rollback | Preview Yes | Protected typed confirmation Yes | Gate = capability checks |

---

## 4. Lock management

Lock screen via Liquibase-supported APIs:

- Scope: DDL or DML.
- Connection and table.
- Locked status, grant time, holder.
- Last operation evidence when locally available.

Release: explicit confirmation; typed connection name on protected environments; audit record
(`LOCK_RELEASED`). Invoke Liquibase release lock; verify unlocked state — **never** update lock row
directly.

Safety matrix row:

| Release lock | Lock details (not SQL) | Protected typed confirmation Yes | Gate No |

Stale lock failure recovery (from full spec): guide user to lock details and audited release.

---

## 5. Operation types

Extend `OperationType`:

```text
ROLLBACK_TAG | ROLLBACK_COUNT | ROLLBACK_DATE | RELEASE_LOCK
```

---

## 6. Testing

### 6.1 Contract tests

MongoDB adapter: connect, parse, status, preview, update, rollback capability honesty, lock
inspect/release, extension compatibility check.

Integration: Testcontainers MongoDB versions supported by pinned extension; bundle loaded via
production classloader path.

### 6.2 Desktop tests

Rollback preview mandatory flow; lock release confirmation; MongoDB connection form distinct from
JDBC.

Threat model revisited for MongoDB before M3 exit.

---

## 7. Requirements traceability (v3)

| Requirement    | Sections | Verification              |
|----------------|----------|---------------------------|
| FR-10 Rollback | 3        | Capability contract tests |
| FR-14 Locks    | 4        | Engine integration        |
| FR-03 MongoDB  | 1, 2     | Adapter + extension tests |

---

## 8. M3 exit criteria

Supported MongoDB operations follow same safety/audit contracts as relational engines. Rollback
limitations accurately displayed. Lock release audited and verified through Liquibase.

Follow-up ADR: ADR-004 (Liquibase + MongoDB extension compatibility policy).
