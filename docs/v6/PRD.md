# Product Requirements Document — liquibase-ui (v6 / P2)

| Field              | Value                                |
|--------------------|--------------------------------------|
| **Version**        | docs/v6 — Future considerations (P2) |
| **Builds on**      | [docs/v5](../v5/)                    |
| **Priority**       | P2 — architecture must not preclude  |
| **Last updated**   | 2026-08-30                           |
| **Technical spec** | [TECH.md](./TECH.md)                 |

### Scope

Future requirements and architectural constraints only. No implementation timeline.

---

## 1. Functional Requirements (P2)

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

## 2. Non-Goals extended (v6)

| #   | Non-goal                                        | Rationale                                       |
|-----|-------------------------------------------------|-------------------------------------------------|
| NG5 | Engines beyond four in v1 (Oracle, SQL Server…) | Added via FR-23 when community demand justifies |

---

## 3. Architectural guardrails (from v1 PRD)

- Promotion state from target/predecessor `DATABASECHANGELOG` (already true in v2+) supports FR-25.
- `liquibase-ui-core` free of JavaFX supports FR-24.
- `EngineCapabilities` + adapter registration supports FR-23 and FR-27.

Any P2 implementation requires ADRs before coding.
