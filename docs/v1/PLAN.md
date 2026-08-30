# Implementation Plan — docs/v1

## Summary

This plan covers the full M0+M1 implementation for `docs/v1`: scaffold a multi-module Java 25 /
Spring Boot 4 + JavaFX 25 application, implement isolated JDBC driver loading,
descriptor/vault/audit storage, Liquibase changelog/status/preview/update workflows, and deliver
desktop UI flows for one rank-1 relational environment.

**Flagged ambiguity:** PRD v1 database scope names 3 relational engines (MySQL, PostgreSQL,
MariaDB), but Open Question Q2 says “all four engines.” This plan assumes v1 remains **3 relational
engines only**, with any fourth engine deferred.

## Assumptions

- The v1 target is the full M0+M1 milestone, not a reduced subset.
- The repository is currently docs-first; implementation modules will be created from scratch.
- Package root follows TECH appendix conventions: `io.github.liquibaseui`.
- English is the only shipping locale for v1, but UI strings are externalized from day one.
- SQL preview is mandatory before update execution, with explicit user confirmation.
- `.claude/skills/i18n-localization/SKILL.md` is not present locally; JavaFX localization patterns
  will follow the loaded JavaFX localization skill.

## Impact analysis

### Files to be created (with purpose)

- `/pom.xml`, `/.mvn/wrapper/*`, `/mvnw`, `/mvnw.cmd` — parent build, pinned versions, wrappers.
- `/liquibase-ui-core/pom.xml` + `src/main/java/io/github/liquibaseui/core/**` — domain model,
  ports, services, typed errors.
- `/liquibase-ui-engine/pom.xml` + `src/main/java/io/github/liquibaseui/engine/**` — Liquibase
  facade, artifact registry, isolated classloaders, relational adapters.
- `/liquibase-ui-store/pom.xml` + `src/main/java/io/github/liquibaseui/store/**` — YAML descriptor
  I/O, vault, audit repository, preferences/paths.
- `/liquibase-ui-app/pom.xml` + `src/main/java/io/github/liquibaseui/app/**` — Spring+JavaFX
  bootstrap, navigation, controllers/viewmodels, background orchestration.
- `/liquibase-ui-app/src/main/resources/fxml/**`, `/css/**`, `/i18n/messages_en.properties` — UI
  views, styles, externalized strings.
- `/liquibase-ui-dist/pom.xml` — v1 distribution skeleton module.
- `/docs/adr/ADR-002.md`, `/docs/adr/ADR-003.md`, `/docs/adr/ADR-004.md` — ADRs referenced by TECH
  Appendix C.
- Test files under each module’s `src/test/java/**` for unit/contract/integration/UI coverage.

### Files to be modified (with reason)

- `/docs/README.md` — add concrete module build/run/test guidance after scaffold exists.
- `/docs/v1/PLAN.md` — this approved implementation plan.
- `/.gitignore` — only if needed to exclude generated local runtime/test artifacts.

### Files that must NOT be touched

- `/docs/v2/**`, `/docs/v3/**`, `/docs/v4/**`, `/docs/v5/**`, `/docs/v6/**`
- `/.claude/**` command and skill files
- Root index stubs `/PRD.md` and `/TECH.md`

### New dependencies or packages required

- Spring Boot 4.x (core + validation)
- JavaFX 25 (`javafx-controls`, `javafx-fxml`, `javafx-graphics`)
- Liquibase OSS 4.x (pinned minor)
- H2 embedded database (audit store)
- YAML library (`jackson-dataformat-yaml` or equivalent)
- Argon2id KDF library + JCE AES-GCM support
- Test stack: JUnit 5, Mockito, AssertJ, ArchUnit, Testcontainers (PostgreSQL/MySQL/MariaDB), TestFX

## Implementation steps

- [x] Task 1: Bootstrap multi-module build and dependency management
    - What: Create parent POM, Maven wrapper, module skeletons, pinned versions, and module wiring.
    - Files: `/pom.xml`, `/mvnw*`, `/.mvn/wrapper/**`, `liquibase-ui-*/pom.xml`
    - Verify: `./mvnw -q -DskipTests validate` succeeds across all modules.

- [x] Task 2: Implement core domain model, ports, and error taxonomy
    - What: Add IDs/aggregates/invariants, typed ports, typed errors, and use-case service
      contracts.
    - Files: `liquibase-ui-core/src/main/java/io/github/liquibaseui/core/**`
    - Verify: Core unit tests for invariants and error mapping pass.

- [x] Task 3: Implement project descriptor repository and validation
    - What: Read/write atomic `liquibase-ui.yaml`, enforce schema validations, and recent-project
      listing.
    - Files: `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/project/**`, core project
      services
    - Verify: Descriptor round-trip + validation tests; path containment and secret-key rejection
      tests.

- [x] Task 4: Implement credential vault and secret-redaction boundary
    - What: Add `vault.enc` with Argon2id + AES-256-GCM entry encryption, unlock/lock lifecycle, and
      redaction helpers.
    - Files: `liquibase-ui-store/src/main/java/io/github/liquibaseui/store/vault/**`, shared
      redaction utilities
    - Verify: Crypto tests (encrypt/decrypt/tamper), auto-lock tests, and no-secret serialization
      tests.

- [x] Task 5: Implement driver/extension artifact registry and isolated runtime
    - What: Scan jars, compute SHA-256, parse manifest/services, publish immutable snapshots,
      isolate classloaders with reference counting.
    - Files: `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/artifact/**`
    - Verify: Integration tests proving dual-version coexistence and corrupt-jar non-fatal behavior.

- [x] Task 6: Implement relational connection adapters and failure classification
    - What: Add PostgreSQL/MySQL/MariaDB adapters, direct `Driver.connect`, connection test flow,
      and actionable error taxonomy.
    - Files: `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/jdbc/**`,
      `.../error/**`, core connection services
    - Verify: Adapter contract tests + classified failure tests (`DRIVER_MISSING`, authentication,
      unreachable host, database missing).

- [x] Task 7: Implement changelog discovery, parse, and validation pipeline
    - What: Parse XML/YAML/JSON/formatted SQL, resolve `include`/`includeAll` under project root,
      and normalize execution tree with rollback markers.
    - Files:
      `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/liquibase/changelog/**`, core
      changelog service
    - Verify: Fixture parser tests for all formats + include ordering + rollback flag detection.

- [x] Task 8: Implement status/history/preview planning services
    - What: Build read-only status/history readers and preview SQL generation (`update-sql`) with
      structured result models.
    - Files: `liquibase-ui-engine/src/main/java/io/github/liquibaseui/engine/liquibase/status/**`,
      `.../preview/**`, core status/operation planner
    - Verify: Contract tests for pending/applied state separation, history field mapping, and
      preview generation.

- [x] Task 9: Implement execution service with preview gate and audit events
    - What: Enforce preview-before-update confirmation, per-connection operation lock, execution
      lifecycle, and audit start/terminal append.
    - Files: core execution service, engine update executor, store audit repository
    - Verify: Integration tests for update flow, lock serialization, and success/failure audit
      terminal events.

- [x] Task 10: Build JavaFX/Spring bootstrap and navigation shell
    - What: `WebApplicationType.NONE` startup, JavaFX lifecycle integration, FXML loader via Spring
      context, background executor/task utilities.
    - Files: `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/bootstrap/**`,
      `.../navigation/**`, app config
    - Verify: App-start smoke test confirms first frame appears without waiting for artifact scan.

- [x] Task 11: Implement v1 UI flows and i18n resources
    - What: Build start/recent projects, project overview, connections, driver inventory, changelog
      browser, status/history, preview/execute, and settings/vault with accessibility cues.
    - Files: `liquibase-ui-app/src/main/resources/fxml/**`, `/css/**`,
      `/i18n/messages_en.properties`, controllers/viewmodels
    - Verify: UI tests for core paths, copy/save preview actions, visual state distinctions, and
      keyboard navigation.

- [x] Task 12: Final hardening, diagnostics, ADRs, and exit validation
    - What: Add log sanitization, threat-model checklist coverage, architecture enforcement tests,
      ADR-002/003/004, and M0/M1 exit validation.
    - Files: app logging config, architecture tests, `docs/adr/ADR-00{2,3,4}.md`, docs updates
    - Verify: Full suite passes; no secret leakage in config/logs/exports; M0+M1 exit criteria met.

## Edge cases and risks

- Missing referenced driver artifact: surface `DRIVER_MISSING` with required Maven coordinates and
  no raw stack traces.
- Corrupt/non-driver JAR: isolate error to that artifact entry; scanning continues and app startup
  remains healthy.
- Multiple versions of same driver: enforce per-artifact classloader isolation and runtime reference
  management.
- Path traversal in changelog includes: reject paths escaping project root.
- Changelog validation failure before mutation: block execution and surface source-location details.
- UI freeze risk: run all DB/Liquibase/store operations off FX thread; update controls only on FX
  thread.
- Secret leakage risk: centralized sanitization/redaction for YAML/logs/audit/preview and
  corresponding tests.
- Concurrent update per connection: guard all mutating use cases with per-connection in-process
  lock.
- Interrupted execution: rely on Liquibase as source of truth and always re-read status/history
  after terminal state.
- Vault UX risk (no recovery): explicit UX warning and lock lifecycle documentation.

## Test plan

- [ ] AC1: Opening a directory without a descriptor offers to initialize one
    - Tested in: Task 3, Task 11
    - How: UI integration test opens descriptor-less directory and verifies initialization prompt
      and descriptor creation.

- [ ] AC2: The descriptor is human-readable YAML, diffable, and contains no secrets
    - Tested in: Task 3, Task 4
    - How: Descriptor serialization/validation tests plus assertions that secrets are excluded.

- [ ] AC3: Recently opened projects are listed on the start screen
    - Tested in: Task 3, Task 11
    - How: Recent-project persistence tests and start-screen rendering test.

- [ ] AC4: JDBC engines: host, port, database, URL override, username, password, driver reference
    - Tested in: Task 6, Task 11
    - How: Connection model/form tests and descriptor persistence checks for all required fields.

- [ ] AC5: "Test connection" reports success or a specific, actionable failure
    - Tested in: Task 6, Task 11
    - How: Adapter failure classification tests plus UI message assertions per error code.

- [ ] AC6: Given a connection referencing an absent driver, when the project opens, then the
  connection shows `DRIVER_MISSING` with the required Maven coordinates
    - Tested in: Task 5, Task 6, Task 11
    - How: Open-project integration test with missing artifact digest and UI assertion for
      missing-driver state + coordinates.

- [ ] AC7: Two versions of the same driver can be present and used by different connections
  simultaneously
    - Tested in: Task 5, Task 6
    - How: Integration test with two driver versions mapped to separate connections running in same
      app session.

- [ ] AC8: A corrupt or non-driver JAR is reported and skipped, not fatal
    - Tested in: Task 5, Task 11
    - How: Registry scan test with malformed/non-driver jar and UI warning row while app remains
      usable.

- [ ] AC9: Refreshing the registry does not require an application restart
    - Tested in: Task 5, Task 11
    - How: Runtime refresh test after file changes in `drivers/` and inventory update assertion
      without restart.

- [ ] AC10: XML, YAML, JSON, and formatted-SQL changelogs are all parsed
    - Tested in: Task 7
    - How: Parser fixture suite covering all four changelog formats.

- [ ] AC11: `include` and `includeAll` are resolved and shown in execution order
    - Tested in: Task 7, Task 11
    - How: Normalized tree ordering tests and UI execution-order rendering checks.

- [ ] AC12: A changeset with no rollback defined is visually marked
    - Tested in: Task 7, Task 11
    - How: Rollback-presence metadata tests plus UI marker assertions.

- [ ] AC13: Pending and applied are visually distinct
    - Tested in: Task 8, Task 11
    - How: Status model tests and UI state-style/icon/label assertions.

- [ ] AC14: History shows deployment id, execution timestamp, and execution time
    - Tested in: Task 8, Task 11
    - How: History mapping tests and UI table-column verification.

- [ ] AC15: Refresh completes without blocking the UI thread
    - Tested in: Task 8, Task 10, Task 11
    - How: UI responsiveness tests during background refresh with FX thread liveness checks.

- [ ] AC16: Available for update (rollback preview in v3)
    - Tested in: Task 8, Task 9
    - How: Preview planner tests verify update preview path is available in v1 scope.

- [ ] AC17: Preview is copyable and savable to a file
    - Tested in: Task 8, Task 11
    - How: UI tests for clipboard copy and file-save output equivalence to generated SQL.

- [ ] AC18: Passwords are encrypted at rest with a key derived from a user master password
    - Tested in: Task 4
    - How: Vault crypto tests validating key derivation + encrypted persistence.

- [ ] AC19: Secrets are absent from `liquibase-ui.yaml`, from logs, and from exported audit records
    - Tested in: Task 4, Task 12
    - How: End-to-end leakage tests using sentinel secrets across descriptor/log/audit/export
      surfaces.

- [ ] AC20: Given a project shared via Git, when a teammate opens it, then they are prompted for
  their own credentials
    - Tested in: Task 4, Task 11
    - How: Simulated second-user flow with missing local vault entry and credential prompt
      assertion.

## Open questions

- Confirm v1 engine scope is exactly MySQL + PostgreSQL + MariaDB (exclude MongoDB).
- Select pinned Liquibase 4.x minor version (OD-04 / Q9).
- Confirm project boundary decision for OD-01 (one project = one repository/directory).
- Confirm vault UX defaults (unlock timing, inactivity timeout, lock-on-exit details).
- Confirm minimum JDBC driver versions for initial compatibility matrix.
- Confirm whether `/docs/README.md` updates are required during M0+M1 or deferred.
