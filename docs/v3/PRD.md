# Product Requirements Document — liquibase-ui (v3 / M3)

| Field              | Value                                 |
|--------------------|---------------------------------------|
| **Version**        | docs/v3 — M3 MongoDB, rollback, locks |
| **Builds on**      | [docs/v2](../v2/) — M2                |
| **Last updated**   | 2026-08-30                            |
| **Technical spec** | [TECH.md](./TECH.md)                  |

### Scope (this version)

MongoDB via `liquibase-mongodb`, rollback by tag/count/date, lock inspection and release.

### Inherited constraints

All [v1](../v1/PRD.md) and [v2](../v2/PRD.md) constraints, plus MongoDB-specific honesty about
rollback limitations and extension/Liquibase version pairing.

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
  field.
- The DDL/DML distinction maps to different change types: DDL ≈ `createCollection`, `createIndex`,
  `dropIndex`; DML ≈ `insertMany`, `runCommand`, `insertOne`.
- Rollback coverage is narrower than for relational engines. The UI must show, per changeset,
  whether a rollback is defined, and must not imply rollback is available when it is not.
- The extension JAR version must match the Liquibase core version. The tool must validate this
  pairing at load time and report a clear error rather than failing at execution time.

---

## 3. User Stories

- As a user with a `DATABASECHANGELOGLOCK` left locked by a crashed run, I want a guided way to
  inspect and release the lock so that I am not blocked indefinitely.

Rollback and MongoDB promotion stories extend v2 promotion flows to MongoDB logical databases.

---

## 4. Functional Requirements

### FR-10 — Rollback

Roll back by tag, count, or date, using Liquibase OSS rollback.

- [ ] Rollback SQL preview is mandatory before execution
- [ ] Changesets without a rollback block are identified before the operation starts
- [ ] For MongoDB, unsupported rollback is stated explicitly rather than attempted

### FR-03 extension — MongoDB connections

- [ ] MongoDB: connection string, database, credentials, extension reference

### FR-14 — Lock management

Detect and release a stale `DATABASECHANGELOGLOCK`.

- [ ] Lock holder and lock time are displayed before any release action
- [ ] Releasing requires explicit confirmation
- [ ] The action is written to the audit log

### FR-07 extension

- [ ] Preview available for rollback and DML execution (DML in v2; rollback in v3)

---

## 5. Non-Functional Requirements

| Area            | Requirement                                                           |
|-----------------|-----------------------------------------------------------------------|
| **Reliability** | Lock release via Liquibase APIs only — never direct lock table writes |
| **Safety**      | Rollback SQL preview mandatory before execution                       |

---

## 6. Risks

| Risk                                                                        | Impact | Mitigation                                                                             |
|-----------------------------------------------------------------------------|--------|----------------------------------------------------------------------------------------|
| MongoDB's non-JDBC, partially-supported model leaks into the UI abstraction | Medium | Model engine abstraction around MongoDB constraints from the start; honest rollback UI |

---

## 7. Timeline and Exit Criteria

**M3 — MongoDB and rollback (3 weeks)**

MongoDB via `liquibase-mongodb`, FR-10, FR-14.

*Exit criteria: a MongoDB logical database is promotable through the same pipeline, with rollback
limitations shown honestly.*
