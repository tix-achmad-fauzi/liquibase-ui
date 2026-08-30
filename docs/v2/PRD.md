# Product Requirements Document — liquibase-ui (v2 / M2)

| Field              | Value                                             |
|--------------------|---------------------------------------------------|
| **Product**        | liquibase-ui                                      |
| **Version**        | docs/v2 — M2 multi-environment and promotion gate |
| **Builds on**      | [docs/v1](../v1/) — M0 + M1                       |
| **Last updated**   | 2026-08-30                                        |
| **Technical spec** | [TECH.md](./TECH.md)                              |

### Scope (this version)

Environment ordering and `protected` flags, DDL promotion gate, DML execution with separate
tracking, cross-environment matrix, full audit log UI and export. Relational engines only (MongoDB
in v3).

### Inherited constraints

All constraints from [v1 PRD](../v1/PRD.md#inherited-constraints-apply-to-all-work), plus:

- Promotion state is derived from live `DATABASECHANGELOG` in predecessor and target — never from a
  local cache for gate decisions.
- DDL and DML lifecycles MUST use separate tracking and lock tables.
- Gate override requires typed reason and permanent audit record.

---

## 1. Goals (this version)

| #  | Goal                                                                                                                             | How we know it succeeded                                                                                         |
|----|----------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------|
| G1 | Make the deployment state of every changeset across every environment visible in one screen                                      | A user can answer "is changeset X in production?" in under 10 seconds without opening a SQL client               |
| G2 | Make it structurally impossible to apply a DDL change to a higher environment that has not succeeded in the environment below it | 100% of DDL executions are gated; the gate cannot be bypassed without an explicitly logged override              |
| G3 | Let DML run wherever it is needed without ceremony, while still being previewed and audited                                      | A DML script can be executed against any environment in ≤ 3 clicks, and every execution appears in the audit log |

---

## 2. Change Management Model

This is the core opinion of the product.

### 2.1 DDL — promotion-gated

**Rule:** a DDL changeset may be applied to environment of rank *N* only if it is recorded as
successfully deployed on the same logical database in the environment of rank *N−1*, and its
checksum there matches the current file.

Mechanics:

1. Changelog files are shared and identical across environments (one Git-tracked source of truth).
   Environments differ only in connection and in what has been applied so far.
2. A successful DDL deployment writes a **Liquibase tag**
   (`liquibase-ui/<logical-db>/<timestamp>`) for rollback/audit convenience.
3. Before execution, liquibase-ui computes the **promotable prefix**: the longest contiguous run of
   changesets, from the top of the changelog, that are `DEPLOYED` in the lower environment.
   Changesets after a gap are `BLOCKED_BY_GATE` and reported as "blocked by gap at changeset X".
4. Rank-1 (lowest) environments have no gate — that is where changes enter the pipeline.
5. **Checksum drift** — if a changeset's current `MD5SUM` differs from the one recorded in the lower
   environment, promotion is blocked with a diff view.
6. **Override** — a user may force promotion past the gate. This requires a typed reason, is
   recorded in the audit log as `GATE_OVERRIDE`, and is surfaced permanently in the environment
   overview.

### 2.2 DML — free-running

**Rule:** DML changesets may be executed against any environment directly, with no promotion
requirement.

Mechanics:

1. DML lives under a separate changelog root (`dml/`) and is tracked in **`DATABASECHANGELOG_DML`**.
   The two lifecycles must never contaminate each other's history.
2. Every DML execution still requires an SQL preview (`update-sql`) and, on `protected`
   environments, a typed confirmation.
3. Every DML execution is recorded in the local audit log with the generated SQL, target connection,
   timestamp, and outcome.
4. DML changesets support Liquibase `contexts` and `labels`.

### 2.3 Trade-off note

Free-running DML means staging and production can diverge in data. This is intentional. The
mitigation is auditability, not restriction.

---

## 3. User Stories

**Setup**

- As a release engineer, I want to define environments with an explicit order so that the tool knows
  what "promote" means for my team.
- As a release engineer, I want to register the same logical database across three environments so
  that promotion tracks the right lineage.

**Daily use**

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

Lock-management story deferred to [v3](../v3/PRD.md).

---

## 4. Functional Requirements

### FR-02 — Environment management

Define environments with a name, integer rank, and `protected` flag.

- [ ] Ranks are unique within a project and define promotion order
- [ ] Reordering environments warns if it would invalidate existing promotion history
- [ ] At least one environment must exist before connections can be added

### FR-08 — DDL execution with promotion gate

Execute `update` against a connection, subject to §2.1.

- [ ] Given a changeset not deployed in the lower environment, when the user attempts to apply it to
  the higher one, then execution is blocked with the specific blocking reason
- [ ] Given a checksum difference against the lower environment, when promotion is attempted, then
  the tool shows a diff and blocks
- [ ] Given a rank-1 environment, when the user runs update, then no gate is applied
- [ ] A successful deployment writes a tag usable for the next promotion
- [ ] Gate override requires a typed reason and is recorded as `GATE_OVERRIDE`

### FR-09 — DML execution (ungated)

Execute DML changesets against any environment.

- [ ] DML is tracked in `DATABASECHANGELOG_DML`, separate from DDL history
- [ ] No promotion state is consulted
- [ ] On `protected` environments, execution requires typing the connection name to confirm
- [ ] DML execution never writes to the DDL tracking table

### FR-11 — Cross-environment overview

A matrix of changesets (rows) by environment (columns) for a logical database, with state per cell.

- [ ] States rendered: `NOT_DEPLOYED`, `PENDING`, `DEPLOYED`, `FAILED`, `CHECKSUM_DRIFT`,
  `BLOCKED_BY_GATE`
- [ ] Clicking a cell shows the underlying `DATABASECHANGELOG` row
- [ ] The matrix remains usable at 500+ changesets (virtualized rendering)

### FR-13 — Audit log

Record every executed operation locally.

- [ ] Fields: timestamp, OS user, project, environment, connection, operation, changesets affected,
  generated SQL, outcome, override reason if any
- [ ] Exportable as CSV and JSON
- [ ] Append-only in normal application use

### FR-07 extension — Protected environments

- [ ] On `protected` environments, preview must be opened at least once before execution is enabled

---

## 5. Non-Functional Requirements (v2 additions)

| Area                       | Requirement                                                                                                           |
|----------------------------|-----------------------------------------------------------------------------------------------------------------------|
| **Protected environments** | Mandatory SQL preview, typed confirmation of the connection name, and a visually distinct UI treatment (color banner) |
| **Safety**                 | Preview-to-execution revalidation; immutable operation plans with fingerprint (see [TECH.md](./TECH.md))              |

---

## 6. Domain Model additions

- **Environment** — integer **rank** defines promotion order; `protected` flag triggers extra
  confirmations.
- **Changeset state** — full set including `CHECKSUM_DRIFT`, `BLOCKED_BY_GATE`.

```
Changeset state (per connection):
  NOT_DEPLOYED | PENDING | DEPLOYED | FAILED | CHECKSUM_DRIFT | BLOCKED_BY_GATE
```

---

## 7. Open Questions (resolve in v2)

| #  | Question                                                                                                                       | Owner       |
|----|--------------------------------------------------------------------------------------------------------------------------------|-------------|
| Q1 | Is tag-based promotion (`update-to-tag`) sufficient, or is a contiguous-prefix `update-count` needed as the primary mechanism? | Engineering |
| Q5 | Should promotion state be derived purely from `DATABASECHANGELOG`, or also persisted locally for offline viewing?              | Engineering |
| Q6 | How are environments with more than one database *of the same logical database* handled (e.g. sharded production)?             | Product     |
| Q7 | What is the minimum viable presentation of a checksum diff so a non-DBA can act on it?                                         | Design      |
| Q8 | Does the audit log need tamper-evidence (hash chaining) in v1, or is append-only sufficient?                                   | Security    |

Default for Q8: append-only sufficient (OD-05 in TECH). Default for Q6: one connection per logical
database per environment.

---

## 8. Timeline and Exit Criteria

**M2 — Multi-environment and the promotion gate (4 weeks)**

FR-02, FR-08, FR-09, FR-11, FR-13.

*Exit criteria: promotion blocks correctly for missing deployment, checksum drift, and gaps; DML
runs
ungated with separate tracking.*

---

## 9. Risks (v2)

| Risk                                                                | Impact            | Mitigation                                                                                      |
|---------------------------------------------------------------------|-------------------|-------------------------------------------------------------------------------------------------|
| The promotion gate is felt as an obstacle and users route around it | High — defeats G2 | Make the compliant path faster than the override path; blocking reasons specific and actionable |

---

## 10. Glossary (v2 terms)

| Term                      | Definition                                                                                                    |
|---------------------------|---------------------------------------------------------------------------------------------------------------|
| **Checksum drift**        | A changeset's current content no longer matches the `MD5SUM` recorded at deployment                           |
| **Promotable prefix**     | The longest contiguous run of changesets, from the top of a changelog, deployed in the next-lower environment |
| **Protected environment** | An environment flagged as requiring additional confirmation before any execution                              |
