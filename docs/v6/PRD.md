# Product Requirements Document — liquibase-ui (v6 / P2)

| Field              | Value                                |
|--------------------|--------------------------------------|
| **Version**        | docs/v6 — Future considerations (P2) |
| **Builds on**      | [docs/v5](../v5/)                    |
| **Priority**       | P2 — architecture must not preclude  |
| **Last updated**   | 2026-08-30                           |
| **Technical spec** | [TECH.md](./TECH.md)                 |
| **Visual spec**    | [docs/mockups/](../mockups/)         |

### Scope

Future requirements and architectural constraints only. No implementation timeline.

**UI guardrail:** The v3 mockup shell (sidebar groups, page header, design tokens) is the **only**
desktop navigation model. P2 features MUST extend it — never replace it with a parallel IA.

---

## 1. Functional Requirements (P2)

These are not built in v1, but the architecture must not preclude them.

- **FR-23** — Additional engines (Oracle, SQL Server, SQLite, H2, CockroachDB). *Requires:
  engine-specific logic behind an interface, never `if (engine == MYSQL)` scattered through the
  codebase.* Connections screen (mockup 6) gains engine-specific form variants via
  `EngineCapabilities` — same master-detail layout.
- **FR-24** — Headless/CLI mode reusing the same core for CI. *Requires: all business logic in
  engine modules with zero JavaFX dependency.* CLI output MUST NOT require mockup UI; parity is
  behavioral (gate, audit, preview), not visual.
- **FR-25** — Team mode with a shared state backend. *Requires: promotion state derived from the
  database, not from local files.* Overview matrix (mockup 1) remains the primary cross-env view.
- **FR-26** — Approval workflow before production promotion. *UI: approval state surfaced on
  Promote DDL screen (mockup 3) as additional gate row or banner — not a new top-level app.*
- **FR-27** — Plugin API for custom change types. *Changelog screen (mockup 2) lists extension
  change types; authoring assistant (FR-18) consumes SPI when both exist.*

---

## 2. Non-Goals extended (v6)

| #   | Non-goal                                                         | Rationale                                       |
|-----|------------------------------------------------------------------|-------------------------------------------------|
| NG5 | Engines beyond four in v1 (Oracle, SQL Server…)                  | Added via FR-23 when community demand justifies |
| NG8 | Second desktop navigation model (tabs, ribbon, web-style router) | Mockup shell is canonical since v3              |

---

## 3. Architectural guardrails (from v1 PRD + v3 UI)

- Promotion state from target/predecessor `DATABASECHANGELOG` (v2+) supports FR-25.
- `liquibase-ui-core` free of JavaFX supports FR-24.
- `EngineCapabilities` + adapter registration supports FR-23 and FR-27.
- **New desktop screens** register under existing sidebar groups (Workspace / Operations /
  Environment / Setup). If a feature does not fit, use dialog or menu — not a new root nav paradigm.
- **New mockups required** before implementing any P2 screen that changes layout beyond adding a
  list item. Update `docs/mockups/` and the relevant `docs/vN/PRD.md` in the same change.

Any P2 implementation requires ADRs before coding.

Implementation guardrails: [PLAN.md](./PLAN.md).
