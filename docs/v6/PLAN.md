# Implementation Plan — docs/v6 (P2)

## Summary

This plan treats `docs/v6` as an architecture-hardening milestone, not full feature delivery for FR-23 to FR-27. The goal is to keep the v3 shell as the only desktop navigation model while adding extension seams, architecture tests, and workflow guardrails so future P2 features can be implemented without redesigning core structure.

No contradiction was found between `PRD.md` and `TECH.md`; both define future constraints and extension points.

## Assumptions

- P2 work in this cycle focuses on guardrails and extension seams, not complete end-user delivery for all FR-23..FR-27.
- Additional engines can start as contract/capability support first, with full adapter behavior phased by ADR decisions.
- CLI scope is a new module skeleton with stable contracts and scriptable output states.
- Approval flow starts with a no-op default policy to preserve current behavior, plus explicit hook points.
- Team mode and plugin API may be implemented as architecture-ready seams first if full behavior depends on unresolved ADR choices.

## Impact analysis

### Files to be created (with purpose of each)

- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/NavDestination*.java`  
  Registry contract and metadata for sidebar destination registration.
- `liquibase-ui-app/src/test/java/io/github/liquibaseui/app/architecture/*`  
  App-level architecture guardrail tests (single shell root, registry completeness, capability-driven UI constraints).
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/port/ApprovalPolicy.java`  
  FR-26 extension port.
- `liquibase-ui-cli/pom.xml` and `liquibase-ui-cli/src/main/java/**`, `src/test/java/**`  
  FR-24 headless CLI module skeleton.
- `docs/adr/ADR-00x-*.md` for FR-23..FR-27 decisions  
  Required ADRs before implementation expansion.

### Files to be modified (with reason for each change)

- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/NavigationShell.java`  
  Replace hardcoded destination handling with registry-driven resolution.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/NavigationStructure.java`  
  Align section/group definitions with registry metadata.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/service/StartupStateService.java`  
  Keep startup destination routing consistent with registry ids.
- `liquibase-ui-core/src/test/java/io/github/liquibaseui/core/architecture/CoreArchitectureBoundaryTest.java`  
  Extend mandatory P2 architecture checks.
- `.github/pull_request_template.md`, `CONTRIBUTING.md`  
  Add mockup gate and ADR exception flow.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/domain/project/EngineType.java`  
  Extend engine enum/capability mapping for FR-23.
- `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/jdbc/*.java` and `JdbcConnectionTester.java`  
  Register and route additional relational adapters through shared contracts.
- `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/project/ProjectDescriptorRepository.java`  
  Support new engine serialization/import defaults.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/ConnectionsViewController.java`  
  Drive form variants from capabilities, not engine branching.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/ExecutionService.java`  
  Insert approval policy check in required execution flow.
- `liquibase-ui-core/src/test/java/io/github/liquibaseui/core/service/ExecutionServiceTest.java`  
  Validate approval allow/deny/no-op paths.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/PromoteDdlController.java`, `liquibase-ui-app/src/main/resources/fxml/promote-ddl-view.fxml`  
  Surface approval state on existing Promote DDL screen.
- `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/liquibase/changelog/LiquibaseChangelogInspector.java`  
  Extend changelog metadata for extension-provided change type signaling.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/ChangelogsController.java`, `liquibase-ui-app/src/main/resources/fxml/changelogs-view.fxml`  
  Render extension change-type badge in existing screen.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/OverviewService.java` and tests  
  Keep FR-25 state derivation strictly live-status-driven.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/port/AuditRepository.java`, `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/audit/H2AuditRepository.java`  
  Preserve backend-replaceable seam for shared audit storage.
- `pom.xml` (root) and selected module poms  
  Add `liquibase-ui-cli` module and test-only architecture dependencies where needed.

### Files that must NOT be touched

- `liquibase-ui-dist/**` for this v6 planning/build scope.
- `docs/v1/**` to `docs/v5/**` feature specifications.
- Root index docs `docs/PRD.md` and `docs/TECH.md`.

### New dependencies or packages required

- `com.tngtech.archunit:archunit-junit5` (test scope where new architecture tests are added).
- No mandatory new runtime dependency for CLI in initial skeleton.

## Implementation steps

- [x] Task 1: ADR baseline for FR-23 to FR-27
    - What: Add or update ADRs for FR-23..FR-27 scope, security, migration implications, and UI impact exceptions.
    - Files: `docs/adr/*.md`, optional cross-link update in `docs/adr/README.md`.
    - Verify: Every FR-23..FR-27 has a corresponding ADR with explicit status and decision.

- [x] Task 2: NavDestination registry contract (G1)
    - What: Introduce destination registry metadata (`group`, `id`, `labelKey`, `fxmlPath`, `controllerClass`, optional `badgeBinding`, optional `mockupRef`) and migrate current sidebar registration to registry usage.
    - Files: `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/*`, `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/service/StartupStateService.java`, nav tests.
    - Verify: Navigation tests confirm all destinations are registered with group + label key and shell behavior remains unchanged.

- [x] Task 3: Mockup gate in contribution workflow (G2)
    - What: Add PR checklist rule requiring updated mockup PNG (or ADR exception) for persistent UI changes.
    - Files: `.github/pull_request_template.md`, `CONTRIBUTING.md`.
    - Verify: Template and contribution docs enforce mockup discipline for UI changes.

- [x] Task 4: Mandatory architecture tests (G3)
    - What: Add architecture tests for: `core` no JavaFX dependency, single `NavigationShell` root, complete nav registry metadata, and no controller-level engine enum branching.
    - Files: `liquibase-ui-core/src/test/java/io/github/liquibaseui/core/architecture/*`, `liquibase-ui-app/src/test/java/io/github/liquibaseui/app/architecture/*`, module poms as needed.
    - Verify: Test suite passes and fails on deliberate rule violations.

- [x] Task 5: Additional engine extensibility seam (FR-23 + G4)
    - What: Extend engine contracts and capability model for Oracle, SQL Server, SQLite, H2, and CockroachDB, ensuring connection/detail UI behavior is capability-driven.
    - Files: `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/domain/project/*`, `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/jdbc/*`, `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/project/ProjectDescriptorRepository.java`, `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/ConnectionsViewController.java`, tests.
    - Verify: New engines can be registered without controller `if (engine == ...)` branching.

- [x] Task 6: Headless CLI module skeleton (FR-24 + G5)
    - What: Add `liquibase-ui-cli` module using `core`, `engine`, and `store` only, with command stubs and scriptable output states.
    - Files: root `pom.xml`, new `liquibase-ui-cli/**`.
    - Verify: `./mvnw -pl liquibase-ui-cli test` passes and module dependency graph excludes JavaFX.

- [x] Task 7: ApprovalPolicy hook and UI state surface (FR-26 + G6)
    - What: Add `ApprovalPolicy` port with no-op default and enforce policy check in `ExecutionService` after gate evaluation and before fingerprint validation; show approval state in Promote DDL screen.
    - Files: `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/port/ApprovalPolicy.java`, `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/ExecutionService.java`, `liquibase-ui-core/src/test/java/io/github/liquibaseui/core/service/ExecutionServiceTest.java`, `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/PromoteDdlController.java`, `liquibase-ui-app/src/main/resources/fxml/promote-ddl-view.fxml`, related viewmodel/i18n files if needed.
    - Verify: Default policy preserves current behavior; denied approvals block execution and UI displays approval state.

- [x] Task 8: Plugin API seam and changelog badge path (FR-27)
    - What: Document plugin SPI contract for custom change types and expose extension-origin changes on Changelog screen using `extension` badge.
    - Files: `docs/adr/*.md` (FR-27 ADR), `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/liquibase/changelog/LiquibaseChangelogInspector.java`, related changelog domain model metadata, `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/ChangelogsController.java`, `liquibase-ui-app/src/main/resources/fxml/changelogs-view.fxml`.
    - Verify: Extension-provided change types appear in DDL/DML lists with consistent badge rendering.

- [x] Task 9: Team-mode backend readiness seam (FR-25)
    - What: Ensure promotion matrix state remains derived from live database status and keep audit persistence replaceable through `AuditRepository` for future shared backend.
    - Files: `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/OverviewService.java`, related tests, `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/port/AuditRepository.java`, `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/audit/H2AuditRepository.java`, optional audit UI source indicator updates.
    - Verify: Snapshot generation tests prove no local promotion cache dependency; audit storage remains port-swappable.

## Edge cases and risks

- Missing destination metadata can break startup routing; enforce fail-fast validation and registry tests.
- Multi-engine defaults/import heuristics can misclassify endpoints; add engine-specific import/serialization tests.
- CLI module may accidentally inherit UI dependencies; enforce dependency boundary checks.
- Approval policy check order is security-sensitive; incorrect ordering can bypass policy or reject valid flows.
- Extension metadata can be absent in plugin jars; define deterministic fallback and warning behavior.
- Shared-backend team mode can introduce unavailability/latency; require explicit error signaling (no silent fallback to stale local state).
- New i18n keys for nav/status labels may be missed; include key presence checks in test coverage where feasible.

## Test plan

- [ ] AC1: **UI guardrail:** The v3 mockup shell (sidebar groups, page header, design tokens) is the **only** desktop navigation model. P2 features MUST extend it — never replace it with a parallel IA.
    - Tested in: Task 2, Task 4
    - How: Navigation registry tests plus architecture tests that enforce a single `NavigationShell` root and existing shell extension model.

- [ ] AC2: **FR-23** — Additional engines (Oracle, SQL Server, SQLite, H2, CockroachDB). *Requires: engine-specific logic behind an interface, never `if (engine == MYSQL)` scattered through the codebase.* Connections screen (mockup 6) gains engine-specific form variants via `EngineCapabilities` — same master-detail layout.
    - Tested in: Task 5, Task 4
    - How: Adapter/capability registration tests, connection import/save tests for new engines, and architecture test preventing controller engine branching.

- [ ] AC3: **FR-24** — Headless/CLI mode reusing the same core for CI. *Requires: all business logic in engine modules with zero JavaFX dependency.* CLI output MUST NOT require mockup UI; parity is behavioral (gate, audit, preview), not visual.
    - Tested in: Task 6, Task 4
    - How: CLI module tests for command/output contract and architecture/dependency tests proving no JavaFX dependency.

- [ ] AC4: **FR-25** — Team mode with a shared state backend. *Requires: promotion state derived from the database, not from local files.* Overview matrix (mockup 1) remains the primary cross-env view.
    - Tested in: Task 9
    - How: Overview service tests assert state derivation from live status inputs and no local authoritative cache behavior.

- [ ] AC5: **FR-26** — Approval workflow before production promotion. *UI: approval state surfaced on Promote DDL screen (mockup 3) as additional gate row or banner — not a new top-level app.*
    - Tested in: Task 7
    - How: `ExecutionService` tests for approve/deny/no-op paths and UI tests for approval state display on existing Promote DDL screen.

- [ ] AC6: **FR-27** — Plugin API for custom change types. *Changelog screen (mockup 2) lists extension change types; authoring assistant (FR-18) consumes SPI when both exist.*
    - Tested in: Task 8
    - How: SPI metadata mapping tests and changelog UI tests confirming extension badge rendering in existing layout.

## Open questions

- FR-23 scope for this cycle: full working adapters for all five engines, or capability/registration scaffolding first?
- FR-24 CLI implementation depth: minimal built-in parser now, or adopt a dedicated CLI framework immediately?
- FR-25 team mode sequencing: remote audit backend adapter now, or interface-only seam first?
- FR-26 approval integration: in-app decision only initially, or external approval system/webhook required now?
- FR-27 SPI versioning: align strictly with Liquibase extension semver, or independent plugin API versioning?
- Plan naming preference: keep guardrail IDs (`G1..G6`) as primary labels, or shift to FR-numbered labels with guardrail cross-reference?
