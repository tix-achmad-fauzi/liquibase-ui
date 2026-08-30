# Technical Specification — liquibase-ui (v6 / P2)

| Field      | Value                            |
|------------|----------------------------------|
| Version    | docs/v6 — Future architecture    |
| Builds on  | [docs/v5/TECH.md](../v5/TECH.md) |
| Source PRD | [PRD.md](./PRD.md)               |

### Scope

Constraints and extension patterns for P2. No delivery plan.

---

## 1. FR-23 — Additional engines

- Register new adapters implementing shared contract suite (v1 §19.2, extended in v3).
- Capabilities drive UI — no engine switches in `core` use cases.
- Driver/extension model unchanged (isolated classloaders, user-supplied JARs).

---

## 2. FR-24 — Headless/CLI mode

- New module e.g. `liquibase-ui-cli` depending on `core`, `engine`, `store` — not `app`.
- Reuse `ExecutionService`, `PromotionGateService`, etc.; stdin/stdout or subcommand UX.
- Spring Boot optional; plain `main` + manual wiring acceptable for CLI.

Verify: architecture test forbids `core` → JavaFX.

---

## 3. FR-25 — Team mode

- Promotion and matrix already read live DB state — no local authoritative promotion cache.
- Future: shared audit backend would replace local H2 via `AuditRepository` port implementation.
- No RBAC in initial team mode spec — out of scope per NG2.

---

## 4. FR-26 — Approval workflow

- Extension point: gate `ExecutionService` with pluggable `ApprovalPolicy` port before fingerprint
  validation.
- Default implementation: no-op (current behavior).

---

## 5. FR-27 — Plugin API

- Extension JARs already scanned in `extensions/` — document SPI for custom change types aligned
  with Liquibase extension model.
- UI: surface extension-provided change types in FR-18 authoring assistant when both ship.

---

## 6. ADRs before P2 work

Each FR-23–27 effort should open an ADR under [docs/adr/](../adr/) covering scope, security, and
migration from v1 single-user desktop assumptions.
