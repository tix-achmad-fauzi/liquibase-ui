# Implementation Plan — docs/v5 (P1)

## Summary

This plan delivers FR-16 through FR-22 as post-v1 P1 enhancements while preserving the v3 shell information architecture. It introduces live Git awareness in the project card and execution safeguards, adds dark mode through token remapping (not layout refactor), and adds optional tooling/workflow enhancements (diff, generate-changelog, drift detection, authoring assistant, properties import, SSH tunnel) through existing `core`/`engine`/`store`/`app` boundaries.

No contradictions were found between `docs/v5/PRD.md` and `docs/v5/TECH.md`. Implementation authority remains TECH when ambiguity appears.

## Assumptions

- P1 work is additive and must not regress v1-v4 P0 behavior.
- Existing v3 navigation destinations remain canonical; new tools use secondary entry points.
- FR-16 default uncommitted scope remains changelog roots (with configurable whole-repo fallback).
- Theme preference persistence is implemented in local app data (`~/.liquibase-ui`) and defaults to light.
- `liquibase.properties` import maps supported fields only and never persists plaintext secrets into descriptor YAML.
- FR-18 and FR-22 are optional P1 features and may be deferred if scope/time requires.

## Impact analysis

### Files to be created (with purpose)

- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/port/GitStatusPort.java` — Port for branch/dirty/uncommitted reads.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/port/SchemaToolsPort.java` — Port for `diff` and `generate-changelog`.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/port/DriftDetectionPort.java` — Port for on-demand drift checks.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/SchemaToolsService.java` — Orchestration service for FR-17.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/DriftDetectionService.java` — Orchestration service for FR-19.
- `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/git/JGitGitStatusAdapter.java` — Engine adapter implementing `GitStatusPort`.
- `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/liquibase/tools/LiquibaseSchemaToolsAdapter.java` — Liquibase-backed schema tooling adapter.
- `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/project/LiquibasePropertiesImporter.java` — Import parser/mapping from `liquibase.properties`.
- `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/preferences/UiPreferencesStore.java` — Persist/read UI preferences (theme).
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/service/ThemeService.java` — Theme application + preference bridge.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/SchemaDiffController.java` — UI flow for FR-17.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/DriftDetectionController.java` — UI flow for FR-19.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/ChangesetAuthoringController.java` — Wizard flow for FR-18.
- `liquibase-ui-app/src/main/resources/fxml/schema-diff-view.fxml` — FR-17 view.
- `liquibase-ui-app/src/main/resources/fxml/drift-detection-view.fxml` — FR-19 view.
- `liquibase-ui-app/src/main/resources/fxml/changeset-authoring-view.fxml` — FR-18 view.
- `liquibase-ui-app/src/main/resources/css/theme-light.css` — Light theme tokens.
- `liquibase-ui-app/src/main/resources/css/theme-dark.css` — Dark theme tokens.

### Files to be modified (with reason)

- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/SidebarProjectCard.java` — Bind live branch/uncommitted badges.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/NavigationShell.java` — Wire Git badge data flow; add secondary tool entry points.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/PageHeader.java` — Add non-sidebar entry affordances for tools/theme when needed.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/viewmodel/ProjectStateViewModel.java` — New observable state (git badges/theme/tool outputs).
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/PromoteDdlController.java` — Dirty-tree pre-execute warning.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/DataFixesController.java` — Dirty-tree pre-execute warning.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/RollbackController.java` — Dirty-tree pre-execute warning.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/ConnectionsViewController.java` — Import action and optional SSH tunnel section wiring.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/FirstLaunchController.java` — Importer entry point.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/SettingsVaultController.java` — Theme toggle UI + interaction.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/bootstrap/LiquibaseUiFxApplication.java` — Load shared + active theme stylesheets.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/config/AppRuntimeConfiguration.java` — Register new services/adapters/preferences beans.
- `liquibase-ui-app/src/main/resources/fxml/connections-view.fxml` — Optional SSH tunnel form and import action.
- `liquibase-ui-app/src/main/resources/fxml/first-launch-view.fxml` — Import action placement.
- `liquibase-ui-app/src/main/resources/fxml/settings-vault-view.fxml` — Theme toggle controls.
- `liquibase-ui-app/src/main/resources/i18n/messages_en.properties` — New user-facing strings.
- `liquibase-ui-app/src/main/resources/css/app.css` — Keep structural classes, move token values to theme files.
- `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/project/ProjectDescriptorRepository.java` — Descriptor mapping support for import and optional tunnel metadata.
- `liquibase-ui-engine/pom.xml` — Add JGit and (if selected) SSH library.
- `liquibase-ui-app/pom.xml` / `liquibase-ui-store/pom.xml` — Add only required dependencies for theme/preferences/import wiring.

### Files that must NOT be touched

- `liquibase-ui-dist/**` (not part of v5 feature implementation scope).
- `docs/v1/**`, `docs/v2/**`, `docs/v3/**`, `docs/v4/**`, `docs/v6/**` feature content.
- `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/security/**` logic (no regressions to secret-handling/redaction guarantees).
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/NavigationStructure.java` destination grouping/order semantics.

### New dependencies or packages required

- `org.eclipse.jgit:org.eclipse.jgit` (FR-16 Git awareness).
- SSH library for FR-22 (recommended: `com.hierynomus:sshj`) if FR-22 is in scope now.
- No new framework stack; stay within current JavaFX + Spring Boot desktop DI architecture.

## Implementation steps

- [x] Task 1: Add v5 core ports and service contracts
    - What: Create `GitStatusPort`, `SchemaToolsPort`, `DriftDetectionPort`, and core services for FR-17/FR-19 orchestration while preserving module boundaries.
    - Files: `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/port/*.java`, `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/*.java`.
    - Verify: Core module compiles; architecture boundary test still passes.

- [x] Task 2: Implement FR-16 Git adapter in engine
    - What: Implement JGit-based branch/uncommitted/dirty logic with changelog-root scoping default and graceful no-repo/no-git handling.
    - Files: `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/git/JGitGitStatusAdapter.java`, `liquibase-ui-engine/pom.xml`.
    - Verify: Engine unit tests with temporary git repositories cover branch, scoped dirty count, and hidden-badge cases.

- [x] Task 3: Wire live Git badges in sidebar project card (FR-16)
    - What: Bind branch and uncommitted badge visibility/text/classes from view-model; hide both badges when unavailable.
    - Files: `SidebarProjectCard.java`, `NavigationShell.java`, `ProjectStateViewModel.java`, `messages_en.properties`, `app.css`.
    - Verify: App tests assert visible `main` gray pill and `N uncommitted` orange pill when fixture repo state requires.

- [x] Task 4: Add dirty-tree confirmation before execute (FR-16)
    - What: Before Promote DDL, Data fixes, and Rollback execute actions, detect dirty tree and show confirmation dialog; proceed only when user acknowledges.
    - Files: `PromoteDdlController.java`, `DataFixesController.java`, `RollbackController.java`, related FXML labels/actions, app service helper if needed.
    - Verify: Controller tests cover dialog shown on dirty state, cancel blocks execution, confirm allows execution.

- [x] Task 5: Introduce theme token split (FR-20)
    - What: Separate shared structure (`app.css`) from token maps (`theme-light.css` and `theme-dark.css`) and load active theme at startup.
    - Files: `LiquibaseUiFxApplication.java`, `app.css`, `theme-light.css`, `theme-dark.css`, `ThemeService.java` (new), `UiPreferencesStore.java` (new).
    - Verify: Tests confirm default light theme and runtime stylesheet swap without restart.

- [x] Task 6: Add persisted theme toggle and chip parity checks (FR-20)
    - What: Add user toggle in Settings; persist preference; ensure status chips keep icon + label + color in both themes with unchanged layout/grouping.
    - Files: `SettingsVaultController.java`, `settings-vault-view.fxml`, `messages_en.properties`, targeted CSS class updates.
    - Verify: UI/controller tests for preference persistence and chip readability/metadata in both themes.

- [x] Task 7: Implement `liquibase.properties` importer backend (FR-21)
    - What: Parse supported keys and map to descriptor/domain structures; reject or skip secret-like persistence.
    - Files: `LiquibasePropertiesImporter.java`, `ProjectDescriptorRepository.java`, any required core contract additions.
    - Verify: Store tests for valid import, partial import, unsupported keys, and secret-safety behavior.

- [x] Task 8: Expose importer entry points (FR-21)
    - What: Add importer actions in First launch and Connections secondary UI actions.
    - Files: `FirstLaunchController.java`, `ConnectionsViewController.java`, `first-launch-view.fxml`, `connections-view.fxml`, `messages_en.properties`.
    - Verify: App/controller tests validate both entry points and resulting model updates.

- [x] Task 9: Implement engine/core support for `diff` and `generate-changelog` (FR-17)
    - What: Add Liquibase-backed compare/generate flows behind `SchemaToolsPort`; preserve preview/plan/audit semantics for mutating outputs.
    - Files: `SchemaToolsPort.java`, `SchemaToolsService.java`, `LiquibaseSchemaToolsAdapter.java`, related DTOs if needed.
    - Verify: Engine integration tests with Testcontainers produce expected diff and changelog output.

- [x] Task 10: Add FR-17 UI entry path (secondary, not sidebar replacement)
    - What: Add Tools/Workspace secondary entry and screen/dialog flow for schema diff and changelog generation.
    - Files: `NavigationShell.java` and/or `PageHeader.java`, `SchemaDiffController.java`, `schema-diff-view.fxml`, `messages_en.properties`.
    - Verify: Navigation tests confirm existing sidebar unchanged and new tooling entry available via secondary UI.

- [x] Task 11: Implement on-demand drift detection (FR-19)
    - What: Add explicit user-triggered drift comparison flow with report-only output and no scheduler.
    - Files: `DriftDetectionPort.java`, `DriftDetectionService.java`, engine adapter implementation, `DriftDetectionController.java`, `drift-detection-view.fxml`.
    - Verify: Service/adapter tests for drift classification and app tests confirming manual trigger only.

- [x] Task 12: Implement changeset authoring assistant (FR-18, optional)
    - What: Add wizard flow for common changeset authoring that writes valid XML/YAML under project root.
    - Files: `ChangesetAuthoringController.java`, `changeset-authoring-view.fxml`, related app service and i18n keys.
    - Verify: Generated files validate through existing changelog parser/service and do not alter Changelogs read-only screen.

- [x] Task 13: Implement optional SSH tunnel connection pre-step (FR-22, optional)
    - What: Add optional SSH tunnel form section and tunnel lifecycle before connection/test operations; keep credential handling unchanged.
    - Files: `ConnectionsViewController.java`, `connections-view.fxml`, engine tunnel classes, descriptor mapping updates, poms for SSH dependency.
    - Verify: Tests for tunnel-enabled and tunnel-disabled connection paths and preserved mockup-6 master-detail layout.

- [x] Task 14: Regression and acceptance closure
    - What: Run targeted module-level tests for touched areas and complete acceptance checklist without changing unrelated behavior.
    - Files: Relevant `src/test/java` in touched modules and `docs/v5/PLAN.md` checkbox updates.
    - Verify: All mapped acceptance criteria below are checked and no P0 regression is observed.

## Edge cases and risks

- Git badge false negatives/positives when repo root differs from project root; resolve by explicit root resolution and path normalization.
- Dirty-tree scope confusion (changelog-only vs whole repo); default to changelog roots and surface clear wording in confirmation dialog.
- JavaFX threading risk during periodic Git refresh; perform I/O off FX thread, update observables on FX thread.
- Theme regressions accidentally changing layout; keep structure in `app.css` and tokens only in theme files.
- Importer may encounter unsupported or secret-bearing keys; enforce strict filtering and explicit user feedback.
- `generate-changelog` outputs may target invalid/escaping paths; enforce project-root containment checks.
- Drift results can be noisy across different engines; normalize evidence format in core service for consistent UI presentation.
- SSH tunnel lifecycle leaks (left-open local ports); ensure deterministic close on success/failure and operation cancellation.

## Test plan

- [x] AC1: Sidebar project card shows current Git branch as a gray pill (e.g. `main`) when project root is a Git repository.
    - Tested in: Task 2, Task 3
    - How: Engine git-fixture tests + app badge binding checks.

- [x] AC2: Sidebar project card shows uncommitted count as an orange pill (e.g. `2 uncommitted`) when working tree has changes under changelog paths (or whole repo — configurable default: changelog roots only).
    - Tested in: Task 2, Task 3
    - How: Scoped change fixtures and app i18n/visibility assertions.

- [x] AC3: When not a Git repo or Git unavailable, badges are hidden — not shown as error.
    - Tested in: Task 2, Task 3
    - How: Adapter no-repo/unavailable cases assert hidden badges with no error placeholder.

- [x] AC4: Before Promote DDL, Data fixes, or Rollback execute: if dirty tree detected, show confirmation dialog explaining execution uses on-disk files which may differ from last commit.
    - Tested in: Task 4
    - How: Controller-level tests for all three execute paths with dirty state.

- [x] AC5: Dirty-tree warning does not block execution — user may proceed after acknowledging.
    - Tested in: Task 4
    - How: Confirm path continues operation; cancel path stops.

- [x] AC6: New entry point under Workspace or Tools — NOT a replacement for mockup sidebar items.
    - Tested in: Task 10
    - How: Navigation tests confirm secondary entry and unchanged sidebar destinations.

- [x] AC7: Follows preview/plan/audit pipeline for mutating outputs.
    - Tested in: Task 9, Task 10
    - How: Service/integration tests assert preview-required and audit event creation for mutating outputs.

- [x] AC8: Wizard-style flow; does not alter mockup Changelogs read-only layout.
    - Tested in: Task 12
    - How: Wizard behavior tests + check that `changelogs-view.fxml` layout/behavior remains read-only.

- [x] AC9: No background scheduler in v5.
    - Tested in: Task 11
    - How: Code-level verification that drift runs only on explicit user action.

- [x] AC10: User preference toggles light (default, mockups) vs dark theme.
    - Tested in: Task 5, Task 6
    - How: Preference persistence tests and runtime toggle assertions.

- [x] AC11: Dark theme remaps CSS design tokens from [v3 TECH](../v3/TECH.md) §1.3 — same sidebar groups, cards, pills, and chip shapes.
    - Tested in: Task 5, Task 6
    - How: CSS token/class checks and targeted UI smoke validation.

- [x] AC12: Status chips retain icon + label + color in both themes.
    - Tested in: Task 6
    - How: UI checks verify semantic label/icon presence and theme color classes.

- [x] AC13: No layout refactor — spacing, nav groups, and screen structure unchanged.
    - Tested in: Task 6, Task 14
    - How: Navigation/layout tests and mockup parity checklist.

- [x] AC14: Importer reachable from First launch or Connections secondary action.
    - Tested in: Task 8
    - How: Action wiring tests in both entry points.

- [x] AC15: SSH tunnel as connection pre-step; credentials unchanged; Connections form gains optional tunnel section without breaking mockup 6 master-detail layout.
    - Tested in: Task 13
    - How: Tunnel/no-tunnel flow tests + layout assertions for preserved master-detail structure.

- [x] AC16: No regression on P0 flows and mockup visual IA.
    - Tested in: Task 14
    - How: Targeted regression tests for promotion gate, audit export, and shell navigation.

- [x] AC17: Feature gated behind clear UI entry points (secondary nav, menu, or dialog — not sidebar takeover).
    - Tested in: Task 10, Task 11, Task 12, Task 13
    - How: Navigation and UI integration tests verify entry-point placement.

- [x] AC18: Audit behavior unchanged unless the feature performs mutations (then FR-13 applies).
    - Tested in: Task 9, Task 10, Task 12, Task 14
    - How: Audit assertions for mutating flows and no unintended audit side effects for read-only flows.

- [x] AC19: FR-16 and FR-20 verified against mockup project card and full screen walkthrough in both themes.
    - Tested in: Task 14
    - How: Full screen walkthrough checklist with explicit project-card and theme parity assertions.

## Open questions

- Should FR-18 and FR-22 be implemented in this cycle, or deferred as optional P1 backlog?
- For FR-17/19 entry point, choose one canonical placement: Workspace secondary action vs top-level Tools affordance.
- Confirm whether to expose a user setting for FR-16 uncommitted scope (changelog roots vs whole repo) in v5.
- For FR-21, should unresolved credentials be imported as placeholder references with immediate vault prompt?
- For FR-22, confirm accepted SSH dependency (`sshj`) and any policy constraints for bundled crypto libraries.
