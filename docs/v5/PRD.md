# Product Requirements Document — liquibase-ui (v5 / P1)

| Field              | Value                           |
|--------------------|---------------------------------|
| **Version**        | docs/v5 — Post-v1 nice-to-haves |
| **Builds on**      | [docs/v4](../v4/) — product v1  |
| **Priority**       | P1 — not required for v1 ship   |
| **Last updated**   | 2026-08-30                      |
| **Technical spec** | [TECH.md](./TECH.md)            |

### Scope

Nice-to-have features (FR-16 through FR-22). Prioritized by issues filed after v1 release rather
than
this document alone.

### Inherited constraints

All P0 behavior from v1–v4 remains unchanged. P1 features MUST NOT weaken promotion gate, audit, or
secret-handling guarantees.

---

## 1. Functional Requirements (P1)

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

---

## 2. Non-Goals (unchanged)

P1 does not add server mode, CI orchestration, bundled drivers, or Liquibase Pro features. See
[v1 PRD §4](../v1/PRD.md#4-non-goals).

---

## 3. Success criteria (per feature)

Each FR-16–22 delivery should include acceptance criteria in the implementing issue/PR. Minimum
bar: no regression on P0 flows; feature gated behind clear UI entry points; audit behavior unchanged
unless the feature performs mutations (then FR-13 applies).
