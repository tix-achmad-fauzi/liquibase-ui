# Implementation Plan — docs/v2 (M2)

## Summary

We will implement the full M2 scope across `core`, `engine`, `store`, and `app`: promotion-gated
DDL, ungated DML with separate tracking tables, immutable fingerprinted operation plans,
cross-environment matrix, and full audit log UI/export. **Two spec mismatches need confirmation**
before coding: PRD says predecessor is rank *N−1*, while TECH defines predecessor as the **nearest
lower rank**; PRD frames tag-based promotion, while TECH sets **`update-count` contiguous-prefix**
as the execution baseline (with runtime tags written after success).

## Assumptions

- TECH.md is the implementation authority when PRD and TECH differ.
- Default for sharded logical DBs remains: one connection per logical DB per environment.
- Audit tamper evidence remains append-only (hash chaining deferred).
- Existing v1 architecture remains: `core` pure domain/use-case, `engine` Liquibase/JDBC adapters,
  `store` persistence, `app` JavaFX UI.
- No RBAC is introduced in M2 (single-user desktop trust model).
- Existing descriptor format is backward-compatible unless we explicitly need `schemaVersion` bump.
- “Diff view” for checksum drift can be a minimal actionable comparison (changeset key + old/new
  checksum + source location), not a full SQL diff.

## Impact analysis

- Files to be created (with purpose of each)
    -
    `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/PromotionGateService.java` —
    contiguous-prefix gate evaluation and blocking reasons.
    - `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/OverviewService.java` —
      build immutable cross-environment matrix snapshots.
    - `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/AuditService.java` — audit
      query and export orchestration.
    - `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/service/EnvironmentService.java` —
      predecessor resolution and reorder-impact checks.
    -
    `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/domain/operation/PromotionGateResult.java` —
    gate decision model/evidence.
    -
    `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/domain/operation/OperationFingerprint.java` —
    immutable plan fingerprint value object.
    -
    `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/domain/overview/MatrixSnapshot.java` (
    and related row/cell records) — overview projection model.
    -
    `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/EnvironmentManagementController.java` —
    environment order/protected management UI.
    -
    `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/CrossEnvironmentMatrixController.java` —
    matrix UI controller.
    - `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/AuditLogController.java` —
      audit list/export UI controller.
    - `liquibase-ui-app/src/main/resources/fxml/environment-management-view.fxml` — environment
      management screen.
    - `liquibase-ui-app/src/main/resources/fxml/cross-environment-matrix-view.fxml` — matrix screen.
    - `liquibase-ui-app/src/main/resources/fxml/audit-log-view.fxml` — audit screen.
    - New focused test classes in each module for gate logic, plan stale checks, DML isolation,
      audit export, and matrix projection.

- Files to be modified (with reason for each change)
    - `.../core/domain/changelog/ChangesetState.java` — add `CHECKSUM_DRIFT`, `BLOCKED_BY_GATE`.
    - `.../core/domain/operation/OperationType.java` — separate DDL and DML operation types.
    - `.../core/domain/operation/OperationPlan.java` — expand immutable plan fields + expiration +
      fingerprint inputs.
    - `.../core/error/ErrorCode.java` — add gate/plan/audit-specific failure codes.
    - `.../core/port/DatabaseStateReader.java` — support gate/history reads needed for
      predecessor/target comparisons.
    - `.../core/port/MigrationEngine.java` — execution contract for scoped DDL/DML operations.
    - `.../core/port/AuditRepository.java` — richer audit event schema/query capabilities.
    - `.../core/service/OperationPlanner.java` — generate immutable plans for DDL and DML.
    - `.../core/service/ExecutionService.java` — revalidation, stale-plan handling, override
      constraints.
    - `.../engine/liquibase/execution/UpdateSqlMigrationEngine.java` — implement `update-count`,
      tagging, scoped execution paths.
    - `.../engine/liquibase/preview/PreviewSqlGenerator.java` — scoped DDL/DML preview generation.
    - `.../engine/liquibase/status/LiquibaseDatabaseStateReader.java` — live state/history reads for
      overview/gate.
    - `.../store/audit/H2AuditRepository.java` — full v2 audit schema + append-only operations +
      export query support.
    - `.../store/project/ProjectDescriptorRepository.java` — environment reorder/protected metadata
      handling as needed.
    - `.../app/navigation/NavigationShell.java` — add v2 navigation destinations.
    - `.../app/view/PreviewExecuteController.java` + `preview-execute-view.fxml` — preview-open
      tracking, typed confirmation, override reason.
    - `.../app/viewmodel/ProjectStateViewModel.java` — app-level state for selected
      project/env/operation screens.
    - `.../app/resources/i18n/messages_en.properties` and `.../css/app.css` — v2 labels, statuses,
      protected visuals.

- Files that must NOT be touched
    - `liquibase-ui-dist/**` (packaging/release pipeline is deferred scope).
    - `docs/v1/**`, `docs/v3/**`, `docs/v4/**`, `docs/v5/**`, `docs/v6/**` (historical/future
      specs).
    - `.claude/**` (skill/command infrastructure).
    - `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/vault/**` unless a direct
      regression is discovered.
    - `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/artifact/**` unless required
      by integration test setup only.

- New dependencies or packages required
    - **Test scope (required for M2 exit criteria):**
        - `org.testcontainers:junit-jupiter`
        - `org.testcontainers:postgresql`
        - `org.testcontainers:mariadb` (or mysql equivalent; choose one MySQL-family engine)
    - **Runtime dependencies:** none expected initially (use existing
      JavaFX/Spring/Liquibase/H2/Jackson stack).

## Implementation steps

- [x] Task 1: Expand v2 domain and error contracts
    - What: Add new changeset states, operation types, and immutable plan fields/fingerprint
      structure; add error codes for gate/staleness/audit failures.
    - Files: `ChangesetState.java`, `OperationType.java`, `OperationPlan.java`, `ErrorCode.java`,
      new `PromotionGateResult.java`, new `OperationFingerprint.java`, related tests.
    - Verify: Core unit tests for invariants, normalization, expiration, and fingerprint
      determinism.

- [x] Task 2: Implement environment lineage and reorder impact checks
    - What: Add predecessor-resolution logic (rank ordering) and service-level reorder warnings tied
      to promotion-history impact.
    - Files: new `EnvironmentService.java`, `ProjectService.java`, `Project.java` (if needed),
      `ProjectDescriptorRepository.java`, related tests.
    - Verify: Tests for unique ranks, predecessor selection, and reorder warning conditions.

- [x] Task 3: Implement promotion gate algorithm
    - What: Build contiguous-prefix evaluator with gap/drift detection, target checksum drift
      detection, and blocked-state marking.
    - Files: new `PromotionGateService.java`, `DatabaseStateReader.java`, new gate-domain records,
      `LiquibaseDatabaseStateReader.java`, related tests.
    - Verify: Critical gate matrix tests (gap, predecessor drift, target drift, partial target
      prefix, nearest-lower-rank behavior).

- [x] Task 4: Implement immutable plan lifecycle and stale-plan detection
    - What: Generate DDL/DML plans with timestamped fingerprint inputs; re-read state before execute
      and fail with `PLAN_STALE` on mismatch.
    - Files: `OperationPlanner.java`, `ExecutionService.java`, `MigrationEngine.java`,
      `OperationPlan.java`, related tests.
    - Verify: Tests where preview-time artifacts/state change causes stale-plan rejection.

- [x] Task 5: Implement gated DDL execution and override flow
    - What: Execute only eligible promotable prefix via `update-count`; write runtime tag after
      success; enforce override constraints and reason length boundaries.
    - Files: `UpdateSqlMigrationEngine.java` (and helper executor classes as needed),
      `ExecutionService.java`, `LiquibaseChangelogInspector.java`, audit event integration tests.
    - Verify: Integration tests for rank-1 ungated behavior, higher-rank gating, tag write on
      success, override persistence.

- [x] Task 6: Implement isolated DML execution path
    - What: Route DML to `DATABASECHANGELOG_DML` / `DATABASECHANGELOGLOCK_DML`, skip predecessor
      gate entirely, fail closed if DDL tables would be used.
    - Files: `OperationType.java`, `OperationPlanner.java`, `UpdateSqlMigrationEngine.java`,
      `PreviewSqlGenerator.java`, `ChangelogRoots.java` + descriptor handling/tests.
    - Verify: Integration tests proving no predecessor reads and no writes to DDL tracking tables
      during DML execution.

- [x] Task 7: Expand audit model, persistence, and export
    - What: Implement full v2 audit fields/events, append-only writes, operation/event sequencing,
      and CSV/JSON export with redaction/formula escaping.
    - Files: `AuditRepository.java`, new `AuditService.java`, `H2AuditRepository.java`, export
      helper(s), audit tests.
    - Verify: Store/core tests for schema completeness, append-only behavior, and export format
      correctness.

- [x] Task 8: Build cross-environment overview projection
    - What: Parse changelog once, read each environment live state concurrently (bounded), apply
      precedence rules, and merge audit annotations.
    - Files: new `OverviewService.java`, new overview-domain records, `StatusService.java` (if
      needed), `LiquibaseDatabaseStateReader.java`, tests.
    - Verify: Service tests for precedence ordering and partial-unavailability handling (
      `UNAVAILABLE` column behavior).

- [x] Task 9: Build environment/protected execution UI flows
    - What: Add environment management screen, protected-environment banner/treatment, typed
      confirmation, preview-open prerequisite gating, and override-reason UI.
    - Files: `NavigationShell.java`, new `EnvironmentManagementController.java`,
      `PreviewExecuteController.java`, new/updated FXML, `messages_en.properties`, `app.css`,
      viewmodel updates.
    - Verify: Controller-level tests plus manual UX checks for enable/disable conditions and
      warnings.

- [x] Task 10: Build matrix and audit log UI
    - What: Add matrix screen with virtualized control and accessible cell states; add cell
      drill-down and audit log view with export actions.
    - Files: new `CrossEnvironmentMatrixController.java`, new `AuditLogController.java`, new FXML
      files, `ProjectStateViewModel.java`, i18n/CSS updates.
    - Verify: UI behavior checks for 500+ rows responsiveness and correct cell detail rendering.

- [x] Task 11: Add integration coverage and finalize M2 validation
    - What: Add cross-engine promotion/DML integration tests and targeted regression suites across
      core/engine/store/app.
    - Files: module `pom.xml` test deps, new integration tests in
      `liquibase-ui-engine/src/test/java/...`, supplemental core/store/app tests.
    - Verify: Targeted module test runs satisfy critical promotion matrix + DML isolation + audit
      requirements.

## Edge cases and risks

- Non-consecutive ranks: wrong predecessor selection could permit invalid promotion; handled by
  explicit nearest-lower-rank resolver tests.
- Checksum drift ambiguity: false positives if path/key normalization differs; handled by normalized
  `ChangesetKey` matching before checksum comparison.
- `runAlways` / `runOnChange`: prefix logic can be unsafe; handled by explicit unsupported-semantics
  gate block.
- Preview-to-execute race: state/artifacts may change after preview; handled by mandatory re-read +
  fingerprint stale rejection.
- Target partially ahead: eligible prefix minus already-deployed target rows must execute correctly;
  handled by gate algorithm tests.
- DML/DDL contamination: accidental table mix can corrupt lineage; handled by hard table-scope
  guards that fail closed.
- Audit DB unavailability/corruption: mutation must fail closed; handled by explicit error
  propagation and disabled execute path.
- UI responsiveness: matrix computation can block FX thread; handled by background execution +
  batched UI updates.
- Partial environment outages: overview should still render other columns; handled with per-column
  `UNAVAILABLE` state.
- Override abuse: bypassing critical invariants; handled by strict non-overridable conditions and
  mandatory typed reason length bounds.

## Test plan

- [ ] AC1: Ranks are unique within a project and define promotion order
    - Tested in: Task 2
    - How: Core/service unit tests for rank uniqueness and sorted predecessor resolution.

- [ ] AC2: Reordering environments warns if it would invalidate existing promotion history
    - Tested in: Task 9
    - How: Service + controller tests that compute and display reorder-impact warnings before save.

- [ ] AC3: At least one environment must exist before connections can be added
    - Tested in: Task 2
    - How: Domain/service tests and UI disable-state checks for connection creation when no
      environment exists.

- [ ] AC4: Given a changeset not deployed in the lower environment, when the user attempts to apply
  it to the higher one, then execution is blocked with the specific blocking reason
    - Tested in: Task 3
    - How: Promotion-gate matrix tests asserting exact blocking reason payload.

- [ ] AC5: Given a checksum difference against the lower environment, when promotion is attempted,
  then the tool shows a diff and blocks
    - Tested in: Task 9
    - How: Gate service drift test + UI test that renders checksum-diff detail and keeps execute
      disabled.

- [ ] AC6: Given a rank-1 environment, when the user runs update, then no gate is applied
    - Tested in: Task 5
    - How: Integration test showing direct DDL execution path for lowest-rank target.

- [ ] AC7: A successful deployment writes a tag usable for the next promotion
    - Tested in: Task 5
    - How: Integration test verifying runtime tag format and presence after successful DDL
      execution.

- [ ] AC8: Gate override requires a typed reason and is recorded as `GATE_OVERRIDE`
    - Tested in: Task 7
    - How: Execution + audit tests for reason validation and persisted `GATE_OVERRIDE` event.

- [ ] AC9: DML is tracked in `DATABASECHANGELOG_DML`, separate from DDL history
    - Tested in: Task 6
    - How: Integration tests verifying DML rows only appear in DML tracking table.

- [ ] AC10: No promotion state is consulted
    - Tested in: Task 6
    - How: DML execution tests asserting no predecessor lookup calls occur.

- [ ] AC11: On `protected` environments, execution requires typing the connection name to confirm
    - Tested in: Task 9
    - How: Controller tests for typed-name validation and execute-button enablement logic.

- [ ] AC12: DML execution never writes to the DDL tracking table
    - Tested in: Task 6
    - How: Integration tests asserting `DATABASECHANGELOG` remains unchanged for DML runs.

- [ ] AC13: States rendered: `NOT_DEPLOYED`, `PENDING`, `DEPLOYED`, `FAILED`, `CHECKSUM_DRIFT`,
  `BLOCKED_BY_GATE`
    - Tested in: Task 10
    - How: Matrix projection and UI rendering tests covering each state.

- [ ] AC14: Clicking a cell shows the underlying `DATABASECHANGELOG` row
    - Tested in: Task 10
    - How: UI/controller tests ensuring selected cell opens mapped changelog/audit detail.

- [ ] AC15: The matrix remains usable at 500+ changesets (virtualized rendering)
    - Tested in: Task 10
    - How: Performance-oriented UI test/manual benchmark with 500+ rows and responsiveness checks.

- [ ] AC16: Fields: timestamp, OS user, project, environment, connection, operation, changesets
  affected, generated SQL, outcome, override reason if any
    - Tested in: Task 7
    - How: Repository schema/assertion tests verifying persisted and retrievable required fields.

- [ ] AC17: Exportable as CSV and JSON
    - Tested in: Task 7
    - How: Export tests validating UTF-8 output shape, timestamps, escaping, and field completeness.

- [ ] AC18: Append-only in normal application use
    - Tested in: Task 7
    - How: Repository/API tests asserting inserts + queries only, no update/delete mutation path.

- [ ] AC19: On `protected` environments, preview must be opened at least once before execution is
  enabled
    - Tested in: Task 9
    - How: UI/controller tests ensuring execution remains disabled until preview-open flag is true.

## Open questions

- Should predecessor selection follow **strict N−1** (PRD) or **nearest lower rank** (TECH)?
- Should checksum drift “diff view” be minimal metadata/checksum comparison or a richer visual diff?
- Do we need to bump `liquibase-ui.yaml` `schemaVersion` for M2, or keep v1 schema with
  backward-compatible interpretation?
- For environment reorder warning, should save be blocked hard or allowed after explicit user
  confirmation?
- For protected environments, should typed confirmation be required on both DDL and DML exactly once
  per execution, or re-prompt after plan regeneration?
- If audit persistence is unavailable, should UI enter a dedicated “recovery mode” screen, or just
  disable mutating actions with inline error state?
