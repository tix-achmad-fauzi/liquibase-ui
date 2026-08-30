# Technical Specification — liquibase-ui (v5 / P1)

| Field      | Value                            |
|------------|----------------------------------|
| Version    | docs/v5 — Post-v1 extensions     |
| Builds on  | [docs/v4/TECH.md](../v4/TECH.md) |
| Source PRD | [PRD.md](./PRD.md)               |

### Scope

Extension points and module touchpoints for P1 features. No new core architecture — implement within
existing modules.

---

## 1. Extension strategy

| FR    | Primary modules                 | Integration approach                                       |
|-------|---------------------------------|------------------------------------------------------------|
| FR-16 | `engine` (optional JGit), `app` | Read-only Git status; warn before `ExecutionService` runs  |
| FR-17 | `engine`                        | Liquibase `diff`, `generate-changelog` via existing facade |
| FR-18 | `app`, `store`                  | New wizard views; write changelog files under project root |
| FR-19 | `engine`, `app`                 | On-demand diff vs expected; no background scheduler in v5  |
| FR-20 | `app`                           | Theme CSS + preferences; reuse i18n resource pattern       |
| FR-21 | `store`, `core`                 | Importer maps `liquibase.properties` → descriptor DTOs     |
| FR-22 | `engine`                        | SSH tunnel as connection pre-step; credentials unchanged   |

All new Liquibase calls remain in `engine`. Controllers stay thin.

---

## 2. Constraints

- `core` MUST remain free of JavaFX.
- No new direct writes to Liquibase tracking tables.
- FR-17/19 mutations follow v2 preview/plan/audit pipeline.
- FR-21 importer MUST NOT embed secrets in YAML output.

---

## 3. Testing

Each P1 feature adds unit tests in touched modules + one UI or integration test proving no P0
regression on promotion and vault flows.

Coverage targets from v4 remain project-wide minimums; P1 is additive.
