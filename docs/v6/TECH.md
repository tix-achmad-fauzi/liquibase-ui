# Technical Specification — liquibase-ui (v6 / P2)

| Field       | Value                            |
|-------------|----------------------------------|
| Version     | docs/v6 — Future architecture    |
| Builds on   | [docs/v5/TECH.md](../v5/TECH.md) |
| Source PRD  | [PRD.md](./PRD.md)               |
| Visual spec | [docs/mockups/](../mockups/)     |

### Scope

Constraints and extension patterns for P2. No delivery plan. Ensures future work extends the v3
mockup shell rather than replacing it.

---

## 1. UI extension model

### 1.1 Sidebar registration contract

Future desktop features register through a single extension point:

```text
NavDestination
├── group: WORKSPACE | OPERATIONS | ENVIRONMENT | SETUP
├── id: stable string key
├── labelKey: i18n
├── fxmlPath: /fxml/...
├── controllerClass
├── badgeBinding: Optional<Observable<Integer>>
└── mockupRef: Optional<path under docs/mockups/>
```

`NavigationShell` loads destinations from a registry (Spring `@Component` list or config). P2 code
MUST NOT hardcode a second `BorderPane` root or alternate menu bar.

### 1.2 When to use dialog vs nav item

| Pattern          | Use when                                                       |
|------------------|----------------------------------------------------------------|
| New sidebar item | Persistent screen users revisit (matches mockups 1–10 pattern) |
| Modal / wizard   | One-off setup (import, diff run, approval request)             |
| Menu action      | Infrequent tools (FR-17-style)                                 |

FR-24 CLI bypasses all of the above.

### 1.3 Mockup discipline

Before merging P2 UI:

1. Add or update PNG in `docs/mockups/`.
2. Add FR-UI acceptance criteria to the implementing version PRD.
3. Extend design tokens in `app.css` / theme files — do not inline colors in controllers.

---

## 2. FR-23 — Additional engines

- Register new adapters implementing shared contract suite (v1 §19.2, extended in v3).
- Capabilities drive UI — no engine switches in `core` use cases.
- Connections form (mockup 6): swap detail template by `EngineCapabilities`; list row shows engine
  badge (same as PostgreSQL / MongoDB today).
- Driver inventory (mockup 8): new artifact types appear in table with same columns.

---

## 3. FR-24 — Headless/CLI mode

- New module e.g. `liquibase-ui-cli` depending on `core`, `engine`, `store` — not `app`.
- Reuse `ExecutionService`, `PromotionGateService`, etc.; stdin/stdout or subcommand UX.
- Spring Boot optional; plain `main` + manual wiring acceptable for CLI.

Verify: architecture test forbids `core` → JavaFX.

CLI JSON/text output mirrors gate states named in mockup 1 legend (`DEPLOYED`, `BLOCKED_BY_GATE`,
etc.) for scriptability.

---

## 4. FR-25 — Team mode

- Promotion and matrix already read live DB state — no local authoritative promotion cache.
- Future: shared audit backend would replace local H2 via `AuditRepository` port implementation.
- Audit log screen (mockup 9) may show remote source indicator — layout unchanged.
- No RBAC in initial team mode spec — out of scope per NG2.

---

## 5. FR-26 — Approval workflow

- Extension point: `ApprovalPolicy` port checked after gate evaluation, before fingerprint
  validation in `ExecutionService`.
- UI: Promote DDL (mockup 3) shows `Awaiting approval` chip on gate rows or disables Promote until
  approved — reuse `StatusChip` component.
- Default implementation: no-op (current behavior).

---

## 6. FR-27 — Plugin API

- Extension JARs already scanned in `extensions/` — document SPI for custom change types aligned
  with Liquibase extension model.
- Changelog screen (mockup 2): extension-provided change types appear in ddl/dml lists with badge
  `extension`.
- FR-18 authoring assistant consumes SPI when both ship.

---

## 7. Architecture tests (mandatory for P2)

| Test                          | Asserts                                                        |
|-------------------------------|----------------------------------------------------------------|
| `core` no JavaFX              | FR-24                                                          |
| `NavigationShell` single root | No alternate shell classes in `app`                            |
| Nav registry                  | All `@NavDestination` entries have `group` + `labelKey`        |
| Engine UI                     | No `if (engine == …)` in `app` controllers — capabilities only |

---

## 8. ADRs before P2 work

Each FR-23–27 effort should open an ADR under [docs/adr/](../adr/) covering scope, security,
migration from v1 single-user desktop assumptions, and UI impact (mockup update or explicit
exception).

Implementation guardrails: [PLAN.md](./PLAN.md).
