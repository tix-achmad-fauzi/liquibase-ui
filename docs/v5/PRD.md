# Product Requirements Document — liquibase-ui (v5 / P1)

| Field              | Value                           |
|--------------------|---------------------------------|
| **Version**        | docs/v5 — Post-v1 nice-to-haves |
| **Builds on**      | [docs/v4](../v4/) — product v1  |
| **Priority**       | P1 — not required for v1 ship   |
| **Last updated**   | 2026-08-30                      |
| **Technical spec** | [TECH.md](./TECH.md)            |
| **Visual spec**    | [docs/mockups/](../mockups/)    |

### Scope

Nice-to-have features (FR-16 through FR-22). Prioritized by issues filed after v1 release rather
than this document alone.

**UI note:** v3 spec'd git badge **slots** on the sidebar project card; v5 wires live data. FR-20
dark theme remaps v3 design tokens — it MUST NOT introduce a second navigation model or layout.

### Inherited constraints

All P0 behavior from v1–v4 remains unchanged. P1 features MUST NOT weaken promotion gate, audit, or
secret-handling guarantees. Mockup shell IA from v3 remains canonical.

---

## 1. Functional Requirements (P1)

### FR-16 — Git awareness

Show current branch and uncommitted changelog changes; warn when executing from a dirty working
tree.

**Acceptance criteria (mockup-aligned):**

- [ ] Sidebar project card shows current Git branch as a gray pill (e.g. `main`) when project root
  is a Git repository.
- [ ] Sidebar project card shows uncommitted count as an orange pill (e.g. `2 uncommitted`) when
  working tree has changes under changelog paths (or whole repo — configurable default: changelog
  roots only).
- [ ] When not a Git repo or Git unavailable, badges are hidden — not shown as error.
- [ ] Before Promote DDL, Data fixes, or Rollback execute: if dirty tree detected, show confirmation
  dialog explaining execution uses on-disk files which may differ from last commit.
- [ ] Dirty-tree warning does not block execution — user may proceed after acknowledging.

### FR-17 — `diff` and `generate-changelog`

Compare two connections and generate a changelog from an existing schema (Liquibase OSS).

- [ ] New entry point under Workspace or Tools — NOT a replacement for mockup sidebar items.
- [ ] Follows preview/plan/audit pipeline for mutating outputs.

### FR-18 — Changeset authoring assistant

Guided forms for common change types, writing valid XML/YAML into the changelog.

- [ ] Wizard-style flow; does not alter mockup Changelogs read-only layout.

### FR-19 — Drift detection

On-demand comparison of live schema against expected state.

- [ ] No background scheduler in v5.

### FR-20 — Dark mode and theming

- [ ] User preference toggles light (default, mockups) vs dark theme.
- [ ] Dark theme remaps CSS design tokens from [v3 TECH](../v3/TECH.md) §1.3 — same sidebar
  groups, cards, pills, and chip shapes.
- [ ] Status chips retain icon + label + color in both themes.
- [ ] No layout refactor — spacing, nav groups, and screen structure unchanged.

### FR-21 — Import from existing `liquibase.properties`

Bootstrap environments and connections from files a team already has.

- [ ] Importer reachable from First launch or Connections secondary action.

### FR-22 — Connection profiles via SSH tunnel

- [ ] SSH tunnel as connection pre-step; credentials unchanged; Connections form gains optional
  tunnel section without breaking mockup 6 master-detail layout.

---

## 2. Non-Goals (unchanged)

P1 does not add server mode, CI orchestration, bundled drivers, or Liquibase Pro features. See
[v1 PRD §4](../v1/PRD.md#4-non-goals).

P1 does not redesign the mockup shell or add parallel navigation (see [v6](../v6/)).

---

## 3. Success criteria (per feature)

Each FR-16–22 delivery should include acceptance criteria in the implementing issue/PR. Minimum
bar:

- No regression on P0 flows and mockup visual IA.
- Feature gated behind clear UI entry points (secondary nav, menu, or dialog — not sidebar
  takeover).
- Audit behavior unchanged unless the feature performs mutations (then FR-13 applies).
- FR-16 and FR-20 verified against mockup project card and full screen walkthrough in both themes.

Implementation tasks: [PLAN.md](./PLAN.md).
