# Implementation Plan — docs/v7 (JavaFX → Vaadin 25 shared server)

> Approved 2026-12-08. Spec inputs: [PRD.md](./PRD.md), [TECH.md](./TECH.md) (written in Task 1).
> Format follows `.claude/commands/vibe-plan.md`.

## Context

`liquibase-ui-app` is a JavaFX 25 desktop shell (`LiquibaseUiFxApplication` → Spring
`WebApplicationType.NONE` → `NavigationShell`). The user wants it rebuilt on **Vaadin 25.3.7**
with **Java 25**, run as a **shared multi-user server**. Decisions made with the user:

| Topic        | Decision                                                                                  |
|--------------|-------------------------------------------------------------------------------------------|
| Runtime      | Shared server (embedded Tomcat via Spring Boot), multi-user                               |
| Migration    | Replace JavaFX in place inside `liquibase-ui-app` (no parallel module)                    |
| Theme        | Vaadin **Aura**, light + dark, tokens mirror `docs/mockups/` palette                      |
| Packaging    | Executable Spring Boot JAR only; jpackage removed from `liquibase-ui-dist`                |
| Auth         | Spring Security form login, local users in H2, Argon2id hashes                            |
| Roles        | `ADMIN` (connections, drivers, vault, users) and `OPERATOR` (preview/execute, read)       |
| Vault        | One server-wide `EncryptedSecretStore`, unlocked by an ADMIN; secrets never reach browser |
| Projects     | Server workspace root; server-side folder picker contained in that root                   |
| Data         | Wire **real** core services (today the JavaFX screens show demo data only)                |
| Extra routes | Preview & Execute, Changeset authoring, Drift detection, Settings (vault/theme/users)     |
| Specs        | Task 1 writes `docs/v7/PRD.md`, `docs/v7/TECH.md`, ADR-028, ADR-029                       |

## Skills (load before building each task)

- Always: `.claude/skills/spring-boot/SKILL.md` (ignore REST/JPA), `design-patterns/SKILL.md`,
  `code-quality/SKILL.md`.
- Vaadin UI: `views-and-navigation`, `vaadin-layouts`, `reusable-components`, `data-providers`,
  `forms-and-validation`, `signals`, `i18n-localization`, `theming`, `vaadin-aura-design-system`,
  `security`, `ui-unit-testing` (browserless), `responsive-layouts`.
- Coverage: `jacoco/SKILL.md` when a task names coverage.
- JavaFX skills are **not** loaded for v7 (they are only needed to read legacy code from git
  history: `git show 25bd274:<path>`).

---

## Summary

v7 replaces the JavaFX desktop shell with a Vaadin Flow 25.3.7 web UI served by Spring Boot 4.1
on Java 25. The app becomes a shared server: users log in, ADMINs manage connections, drivers,
the shared vault and user accounts, and OPERATORs preview and execute migrations. The same
four-group sidebar IA (Workspace / Operations / Environment / Setup) and mockup visuals are kept,
now as a Vaadin `AppLayout` + `SideNav`. Unlike today's UI, every screen is wired to the real
core use cases (`OverviewService`, `ExecutionService`, `PromotionGateService`, `RollbackService`,
`LockService`, `AuditService`, …). That requires new engine adapters, because the engine only
has seams (`PreviewSqlGenerator`, `UpdateExecutor`, status suppliers) and no Liquibase runtime
that resolves a `ConnectionId` to a live database.

**Contradictions with existing docs, which this plan intentionally overrides (ADR-028/029 in Task
1):**

1. AGENTS.md §1, §4 rule 7 ("No HTTP server", `WebApplicationType.NONE`), §4 rule 14 (no
   web/server mode, no multi-user RBAC), §11 ("no web UI"), and CLAUDE.md §1/§6.1.
2. AGENTS.md design priority 4 ("Keep the JavaFX UI responsive") becomes "Keep the Vaadin UI
   responsive: no blocking work on request/UI threads".
3. v6 PRD NG8 ("no web-style router"): the **IA** stays the same (one shell, same groups); only
   the rendering tech changes. ADR-028 records this interpretation.
4. v4 packaging (jpackage installers) is withdrawn in favour of an executable JAR.
5. v6 TECH §1.1 `NavDestination.fxmlPath/controllerClass` becomes `viewClass` + `requiredRole`.
6. `docs/v7` has no PRD/TECH yet; acceptance criteria below are **drafted here** and copied into
   `docs/v7/PRD.md` verbatim in Task 1.

## Assumptions

- Vaadin 25.3.x requires **Spring Boot ≥ 4.1** (official compatibility page) → bump from 4.0.0
  to the latest 4.1.x patch. Node.js 24 is auto-downloaded by `vaadin-maven-plugin` for the
  production frontend build; dev mode uses Vaadin's pre-compiled bundle.
- `browserless-test-junit6` (free/Apache-2.0 since Vaadin 25.1) is the UI test tool, which
  implies aligning the repo's JUnit from 5.13.4 to the JUnit 6 line that Spring Boot 4.1 manages.
  Exact coordinates are verified in Task 3.
- Single server node. `InMemoryConnectionOperationLock` is sufficient; clustering is out of scope.
- TLS terminates at a reverse proxy; the app listens on HTTP. Default bind `127.0.0.1:8080`,
  overridable via `server.address` / `server.port`. Going network-wide is an explicit operator
  choice.
- Data dir default stays `~/.liquibase-ui` (configurable `liquibase-ui.data-dir`), so existing
  vault, audit, preferences and drivers are reused unchanged. New `users.mv.db` is added there.
- Drivers/extensions are still placed in `<data-dir>/drivers|extensions` by the server operator (no
  in-app JAR upload: uploading JARs = code execution on the server).
- Git checkout and pull of project repos happen outside the app (JGit status read-only, as today).
- Audit actor = authenticated username (replaces OS user). The Spring Security context is
  propagated to background threads.
- Per-user theme preference is stored on the user record (not the global `UiPreferencesStore`).
- Two sessions may open the same project; `liquibase-ui.yaml` writes stay atomic, last writer
  wins, and the UI reloads on save conflict (see Risks).
- `liquibase-ui-cli` is untouched and must keep building.
- Existing i18n path `i18n/messages_en.properties` is kept; a custom `I18NProvider` reads it.

## Impact analysis

### Files to be created

| Path (under `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/` unless absolute)                                                                                                                       | Purpose                                                                                                                                           |
|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------|
| `docs/v7/PRD.md`, `docs/v7/TECH.md`                                                                                                                                                                            | v7 requirements + technical spec (ACs below)                                                                                                      |
| `docs/adr/ADR-028.md`                                                                                                                                                                                          | Vaadin shared-server runtime, NG8 interpretation, JAR-only dist                                                                                   |
| `docs/adr/ADR-029.md`                                                                                                                                                                                          | Auth, two-role RBAC, server-unlocked shared vault, workspace root                                                                                 |
| `bootstrap/LiquibaseUiApplication.java`                                                                                                                                                                        | `@SpringBootApplication` servlet `main` (replaces Launcher/FxApplication)                                                                         |
| `bootstrap/AppShell.java`                                                                                                                                                                                      | `AppShellConfigurator`: `@Push`, Aura stylesheet, page title, PWA off                                                                             |
| `config/LiquibaseUiProperties.java`                                                                                                                                                                            | `@ConfigurationProperties("liquibase-ui")`: `dataDir`, `workspaceRoot`, `vaultIdleTimeout`, executor size                                         |
| `config/CoreServiceConfiguration.java`                                                                                                                                                                         | Beans for all core services + store/engine adapters (pure `new`, no annotations in core)                                                          |
| `config/ExecutionConfiguration.java`                                                                                                                                                                           | Bounded `ExecutorService` wrapped in `DelegatingSecurityContextExecutorService`                                                                   |
| `security/SecurityConfiguration.java`                                                                                                                                                                          | `VaadinSecurityConfigurer`, login view, logout, role mapping                                                                                      |
| `security/UserAccountDetailsService.java`, `security/Argon2PasswordEncoder.java`                                                                                                                               | Spring Security adapters over core `UserAccountService` / argon2-jvm                                                                              |
| `security/AuthenticatedUserProvider.java`                                                                                                                                                                      | `OsUserProvider` impl from `SecurityContextHolder`                                                                                                |
| `security/FirstAdminSetupGuard.java`                                                                                                                                                                           | Allows `/setup` only while zero users exist                                                                                                       |
| `layout/MainLayout.java`                                                                                                                                                                                       | The **single** `AppLayout`: drawer `SideNav` by group, header (title, logical DB `ComboBox`, Schema tools, user menu), project card, vault footer |
| `layout/SidebarProjectCard.java`, `layout/PageHeader.java`                                                                                                                                                     | Ports of the JavaFX equivalents (git badges loaded async)                                                                                         |
| `navigation/NavDestination.java`, `NavGroup.java`, `NavigationRegistry.java`                                                                                                                                   | Registry rewritten: `viewClass`, `requiredRole`, `labelKey`, `mockupRef`                                                                          |
| `session/ProjectSession.java`                                                                                                                                                                                  | `@VaadinSessionScope` open project, selected connection/logical DB                                                                                |
| `session/ProjectRequiredGuard.java`                                                                                                                                                                            | `BeforeEnterListener` redirecting to First launch when no project                                                                                 |
| `session/OpenProjectRegistry.java`                                                                                                                                                                             | Server-wide `ConnectionId → (projectRoot, DatabaseConnection)` lookup for engine runtime                                                          |
| `ui/BackgroundTasks.java`                                                                                                                                                                                      | Runs work on executor, returns via `UI.access`, maps `CoreException` → i18n notification                                                          |
| `ui/StatusChip.java`, `ui/TypedConfirmationField.java`, `ui/PreviewExecutePanel.java`, `ui/WorkspaceFolderPicker.java`, `ui/DirtyTreeConfirmDialog.java`                                                       | Reusable components                                                                                                                               |
| `presentation/ExecutionGate.java`, `presentation/MatrixRowMapper.java`, `presentation/AuditExportFormatter.java`, `presentation/*RowView.java`                                                                 | FX-free logic extracted from `ProjectStateViewModel`                                                                                              |
| `i18n/MessagesI18nProvider.java`                                                                                                                                                                               | `I18NProvider` over `i18n/messages*.properties`                                                                                                   |
| `view/{overview,changelogs,promote,datafixes,rollback,connections,locks,drivers,audit,firstlaunch,schematools,preview,authoring,drift,settings,login,setup}/*View.java`                                        | One `@Route` per screen (17 routes)                                                                                                               |
| `liquibase-ui-app/src/main/resources/application.yaml`                                                                                                                                                         | Server bind, Vaadin, `liquibase-ui.*` defaults                                                                                                    |
| `liquibase-ui-app/src/main/resources/META-INF/resources/styles/liquibase-ui.css                                                                                                                             | Aura token overrides: the 69 `-color-*` tokens mapped to `--aura-*`/custom props, light + dark                                                    |
| `liquibase-ui-core/.../domain/user/{UserAccount,UserId,Role}.java`, `core/port/UserAccountRepository.java`, `core/port/PasswordHasher.java`, `core/service/UserAccountService.java`                            | User domain + use cases (Spring-free)                                                                                                             |
| `liquibase-ui-store/.../user/H2UserAccountRepository.java`, `store/user/Argon2PasswordHasher.java`                                                                                                             | `users.mv.db`, owner-only perms                                                                                                                   |
| `liquibase-ui-engine/.../runtime/LiquibaseConnectionRuntime.java` (+ `ConnectionDescriptorLookup` port in core)                                                                                                | `ConnectionId` → vault credential → isolated driver `Driver.connect()` → optional SSH tunnel → Liquibase `Database`; restores TCCL                |
| `liquibase-ui-engine/.../liquibase/execution/LiquibaseUpdateExecutor.java`, `.../preview/LiquibasePreviewSqlGenerator.java`, `.../status/LiquibaseStatusSuppliers.java`, `.../locks/LiquibaseLockAdapter.java` | Real implementations behind existing seams; lock release via Liquibase command, not SQL                                                           |
| Tests mirroring each new class (browserless view tests, core fakes, store temp-dir, engine Testcontainers)                                                                                                     |                                                                                                                                                   |

### Files to be modified

| Path                                                                                                                                 | Reason                                                                                                                                                                                                  |
|--------------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `pom.xml` (root)                                                                                                                     | Spring Boot 4.1.x, `vaadin.version=25.3.7` + `vaadin-bom`, JUnit 6 alignment, `maven-enforcer` Java `[25,26)`, remove `javafx.version`                                                                  |
| `liquibase-ui-app/pom.xml`                                                                                                           | Drop `javafx-*`; add `vaadin-spring-boot-starter`, `spring-boot-starter-security`, `browserless-test-junit6`, `archunit-junit5`, `spring-boot-starter-test`; `vaadin-maven-plugin` `production` profile |
| `liquibase-ui-app/.../config/AppRuntimeConfiguration.java`                                                                           | Becomes data-dir/workspace-root aware; split into the config classes above                                                                                                                              |
| `liquibase-ui-app/.../service/StartupStateService.java`                                                                              | Remove JavaFX properties; driver scan state only                                                                                                                                                        |
| `liquibase-ui-app/.../service/ThemeService.java`                                                                                     | Remove `Scene`; per-user Aura color scheme                                                                                                                                                              |
| `liquibase-ui-app/.../service/DirtyTreeConfirmationService.java`                                                                     | Callback-based prompt; uses the session's project root instead of `user.dir`                                                                                                                            |
| `liquibase-ui-app/.../service/ChangesetAuthoringService.java`                                                                        | Takes the project root from the caller (no `user.dir`)                                                                                                                                                  |
| `liquibase-ui-app/src/main/resources/i18n/messages_en.properties`                                                                    | New keys; replace hard-coded English                                                                                                                                                                    |
| `liquibase-ui-app/src/main/resources/logback-spring.xml`                                                                             | Add a rolling file appender under `<data-dir>/logs`; keep the masking pattern                                                                                                                           |
| `liquibase-ui-app/src/test/.../architecture/AppArchitectureGuardrailTest.java`                                                       | Single `AppLayout`, registry completeness, no `EngineType` branching in views, ArchUnit layering                                                                                                        |
| `liquibase-ui-store/.../{EncryptedSecretStore,ProjectDescriptorRepository,UiPreferencesStore}.java`                                  | **Only if needed**: they already accept a `Path`; remove `user.home` defaults from app usage, not from the store                                                                                        |
| `liquibase-ui-core/.../port/OsUserProvider.java`                                                                                     | Javadoc only: "acting user" semantics                                                                                                                                                                   |
| `liquibase-ui-core/src/test/.../CoreArchitectureBoundaryTest.java`, `liquibase-ui-cli/src/test/.../CliArchitectureBoundaryTest.java` | Also forbid `com.vaadin` and `org.springframework.security`                                                                                                                                             |
| `liquibase-ui-dist/pom.xml`, `liquibase-ui-dist/src/main/jpackage/common/NOTICE`                                                     | Remove jpackage exec + OS profiles; assemble JAR + LICENSE/NOTICE; NOTICE: remove OpenJFX, add Vaadin (Apache-2.0)                                                                                      |
| `AGENTS.md`, `CLAUDE.md`, `.claude/CLAUDE.md`, `CURSOR.md`, `docs/README.md`, `docs/adr/README.md`                                   | Product/stack/safety-rule amendments, skill map → Vaadin skills, v7 index row                                                                                                                           |

### Files to be deleted (in Task 4)

All JavaFX UI: `bootstrap/LiquibaseUiLauncher.java`, `bootstrap/LiquibaseUiFxApplication.java`,
`navigation/{NavigationShell,FxmlViewLoader,PageHeader,SidebarProjectCard}.java`,
`view/*Controller.java` (21), `viewmodel/ProjectStateViewModel.java`, `resources/fxml/*` (23),
`resources/css/*` (3), and FX/FXML-coupled tests (`ThemeServiceTest`, `SettingsVaultControllerTest`,
`ConnectionsViewControllerTunnelTest`, `*ViewSpecTest` FXML string checks,
`NavigationShellSecondaryEntrySpecTest`, `SidebarProjectCardSpecTest`, `StatusChipStyleSpecTest`,
`ExecutionDirtyTreeGuardControllerTest`, `LiquibasePropertiesImportControllerTest`). Their behaviour
is re-specified as browserless tests in the screen tasks. Legacy source stays readable via
`git show 25bd274:<path>`.

### Files that must NOT be touched

- `liquibase-ui-core` domain/services other than the additions listed (no change to gate,
  fingerprint, redaction or execution rules).
- `liquibase-ui-cli/src/main/**`.
- `docs/v1` … `docs/v6` (cross-links only), `docs/mockups/**`, `graphify-out/**`.
- `.cursor/skills/**` and `.claude/skills/**` bodies (the JavaFX skills stay for history).
- Liquibase tracking-table access paths (no new SQL against `DATABASECHANGELOG*`).

### New dependencies

| Dependency                                                                  | Scope      | Reason                                             |
|-----------------------------------------------------------------------------|------------|----------------------------------------------------|
| `com.vaadin:vaadin-bom:25.3.7` (import), `vaadin-spring-boot-starter`       | app        | UI framework                                       |
| `spring-boot-starter-security` (via Boot 4.1 BOM)                           | app        | Login, roles                                       |
| `spring-boot-starter-actuator` (via Boot 4.1 BOM)                           | app        | `/actuator/health` only (open question 3)          |
| `com.vaadin:browserless-test-junit6`                                        | test       | UI unit tests without browser                      |
| `org.springframework.boot:spring-boot-starter-test`, `spring-security-test` | test       | Context and security tests                         |
| `archunit-junit5` (already managed)                                         | test (app) | Layering rules                                     |
| `vaadin-maven-plugin`                                                       | build      | `prepare-frontend` + `build-frontend` on every `package` (pre-built bundle, no Node) |
| Removed: `org.openjfx:javafx-controls`, `javafx-fxml`                       | —          | —                                                  |

---

## Implementation steps

### Phase A — Specs and governance

- [x] Task 1: Write v7 spec and ADRs
    - What: `docs/v7/PRD.md` (scope, FR-V7-01…, non-goals, ACs copied from the Test plan
      below), `docs/v7/TECH.md` (stack versions, runtime/bind model, security, vault, session
      model, threading/push, engine runtime, data dir, packaging, testing), ADR-028 (web runtime,
      NG8 interpretation, JAR dist), ADR-029 (auth/RBAC/vault/workspace). Index rows in
      `docs/README.md` and `docs/adr/README.md`.
    - Files: `docs/v7/PRD.md`, `docs/v7/TECH.md`, `docs/adr/ADR-028.md`, `docs/adr/ADR-029.md`,
      `docs/README.md`, `docs/adr/README.md`
    - Verify: user reviews; every AC in this plan appears verbatim in PRD.md; TECH and PLAN
      agree on versions.

- [x] Task 2: Amend agent guidance
    - What: AGENTS.md product table (UI = Vaadin 25.3.7, servlet runtime), rewrite rules 7/11/14
      (HTTP server allowed only as the Vaadin app; still no REST/MVC controllers; Actuator per
      Open question 3), app module description, skill table
      → Vaadin skills, Vaadin naming (`*View` in `app.view.<screen>`). Mirror in CLAUDE.md,
      `.claude/CLAUDE.md`, CURSOR.md.
    - Files: `AGENTS.md`, `CLAUDE.md`, `.claude/CLAUDE.md`, `CURSOR.md`
    - Verify: no remaining statement that forbids the v7 runtime; files consistent with each
      other.

### Phase B — Platform

- [x] Task 3: Build baseline upgrade
    - What: root POM → Spring Boot 4.1.x latest patch, `vaadin.version` 25.3.7 + BOM import,
      JUnit 6 alignment, `maven-enforcer-plugin` requiring Java 25. JavaFX is left in place for
      now so the build stays green.
    - Files: `pom.xml`
    - Verify: `./mvnw -DskipTests validate`; `./mvnw test` green for core/engine/store/cli/app
      (engine Testcontainers need Docker).

- [x] Task 4: Remove the JavaFX layer and extract FX-free logic
    - What: delete the files listed above; move execution-gate, data-fix/rollback enablement,
      matrix/audit/changelog mappers and the CSV (formula-injection guard) / JSON export from
      `ProjectStateViewModel` into `app.presentation`; make `StartupStateService`, `ThemeService`
      and `DirtyTreeConfirmationService` JavaFX-free; drop the JavaFX deps and `javafx.version`.
      Port `ProjectStateViewModelTest` / `StartupStateServiceTest` /
      `DirtyTreeConfirmationServiceTest` assertions to the new pure classes.
    - Files: `liquibase-ui-app/**` (deletions + `presentation/*`, `service/*`),
      `liquibase-ui-app/pom.xml`, `pom.xml`
    - Verify: `./mvnw -pl liquibase-ui-app -am test`;
      `grep -ri javafx --include=*.java --include=pom.xml .` returns nothing outside docs.

- [x] Task 5: Vaadin bootstrap
    - What: `LiquibaseUiApplication` (servlet), `AppShell` (`@Push`, Aura), `application.yaml`
      (bind `127.0.0.1:8080`, `vaadin.launch-browser=false`, `liquibase-ui.*`),
      `LiquibaseUiProperties` with validation (workspace root exists, data dir created owner-only),
      `MessagesI18nProvider`, Aura token stylesheet (light/dark from the 69 legacy tokens),
      rolling file log under `<data-dir>/logs`, temporary placeholder route;
      `spring-boot-starter-actuator` with only `/actuator/health` exposed (TECH §5.6).
    - Files: `bootstrap/*`, `config/LiquibaseUiProperties.java`, `i18n/MessagesI18nProvider.java`,
      `resources/application.yaml`, `resources/logback-spring.xml`, `resources/META-INF/resources/styles/*`, `.gitignore`,
      `liquibase-ui-app/pom.xml`
    - Verify: `./mvnw -pl liquibase-ui-app -am package`; `java -jar …` starts; `curl -sI
      http://127.0.0.1:8080/` → 200; browserless test renders the placeholder;
      `MessagesI18nProviderTest`.

- [x] Task 6: Core service wiring
    - What: `CoreServiceConfiguration` builds all core services from data-dir paths
      (`ProjectDescriptorRepository`, `EncryptedSecretStore(vault, clock)`,
      `H2AuditRepository(audit file)`, `FileSystemArtifactRegistry`, `JGitGitStatusAdapter`,
      `SystemClockPort`, `InMemoryConnectionOperationLock` singleton, `ApprovalPolicy.allowAll()`,
      `AuthenticatedUserProvider`); `ExecutionConfiguration` bounded executor with
      security-context propagation and graceful shutdown.
    - Files: `config/CoreServiceConfiguration.java`, `config/ExecutionConfiguration.java`,
      `config/AppRuntimeConfiguration.java` (deleted or reduced),
      `security/AuthenticatedUserProvider.java`
    - Verify: `ApplicationContextWiringTest` (`@SpringBootTest`, temp data dir) asserts every core
      service bean exists and `ConnectionOperationLock` is a singleton.

### Phase C — Security

- [x] Task 7: User domain in core
    - What: `UserAccount` record (id, username, passwordHash, role, enabled, themeId,
      failedLoginCount, lastFailedLoginAt, lockedUntil — TECH §5.2/§5.4),
      `Role {ADMIN, OPERATOR}`, `UserAccountRepository` + `PasswordHasher` ports,
      `UserAccountService` (createFirstAdmin only when zero users; create/disable/reset by
      ADMIN; username/password policy; login throttling/lockout decisions; typed `CoreException`s
      with all new `ErrorCode`s from TECH §14, incl. `VAULT_LOCKED`, `VAULT_PASSWORD_INVALID`,
      `PATH_OUTSIDE_ROOT`).
    - Files: `liquibase-ui-core/.../domain/user/*`,
      `core/port/{UserAccountRepository,PasswordHasher}.java`,
      `core/service/UserAccountService.java`, `core/error/ErrorCode.java`, tests with in-memory
      fakes
    - Verify: `./mvnw -pl liquibase-ui-core test`; architecture test still passes.

- [x] Task 8: User store
    - What: `H2UserAccountRepository` (`<data-dir>/users.mv.db`, schema init, owner-only perms,
      unique username), `Argon2PasswordHasher` (argon2-jvm, already pinned).
    - Files: `liquibase-ui-store/.../user/*`, tests
    - Verify: `./mvnw -pl liquibase-ui-store test` (temp dir; hash never equals plaintext;
      verify works; duplicate username rejected).

- [x] Task 9: Spring Security + login/setup views
    - What: `SecurityConfiguration` with `VaadinSecurityConfigurer`; `LoginView`
      (`@AnonymousAllowed`); `SetupView` creating the first ADMIN (only while zero users,
      enforced server-side by `FirstAdminSetupGuard`); `UserAccountDetailsService`; logout;
      session fixation protection; failed-login delay + lockout (TECH §5.4); anonymous
      `/actuator/health`.
    - Files: `security/*`, `view/login/LoginView.java`, `view/setup/SetupView.java`, i18n keys
    - Verify: `SecurityConfigurationTest` (spring-security-test: anonymous → redirect to login;
      setup denied once a user exists); browserless `LoginViewTest`, `SetupViewTest`.

### Phase D — Engine runtime (real data)

- [x] Task 10: Connection runtime
    - What: core port `ConnectionDescriptorLookup` (ConnectionId → project root +
      `DatabaseConnection`), implemented by app `OpenProjectRegistry`; engine
      `LiquibaseConnectionRuntime` opening a per-operation connection: vault credential
      (`SecretStore`) → `ArtifactRegistry` isolated classloader → `Driver.connect()` → optional
      `JschSshTunnelGateway` → Liquibase `Database`; TCCL set/restore; all failures through
      `ConnectionFailureClassifier`; redaction of URL user-info.
    - Files: `core/port/ConnectionDescriptorLookup.java`, `engine/runtime/*`,
      `app/session/OpenProjectRegistry.java`, tests
    - Verify: engine unit tests (fakes) + Testcontainers PostgreSQL test opening and closing a
      connection with a driver JAR from a temp drivers dir; vault-locked → typed error.

- [x] Task 11: Preview and execute adapters
    - What: `LiquibasePreviewSqlGenerator` (update-sql, scoped DDL/DML tracking tables),
      `LiquibaseUpdateExecutor` (update / update-count / rollback by tag, count, date),
      `TagWriter`; wire `PreviewMigrationEngine` / `UpdateSqlMigrationEngine` beans.
    - Files: `engine/liquibase/preview/LiquibasePreviewSqlGenerator.java`,
      `engine/liquibase/execution/LiquibaseUpdateExecutor.java`,
      `app/config/CoreServiceConfiguration.java`, tests
    - Verify: Testcontainers: preview returns SQL without mutating; execute applies a changeset
      and Liquibase records it; no direct SQL against tracking tables (ArchUnit/grep).

- [x] Task 12: Status, history and lock adapters
    - What: status/history suppliers for `LiquibaseDatabaseStateReader`;
      `LiquibaseLockAdapter` implementing `LockService.LockInspector` / `LockReleaser` via
      Liquibase's lock service / `releaseLocks` command.
    - Files: `engine/liquibase/status/LiquibaseStatusSuppliers.java`,
      `engine/liquibase/locks/LiquibaseLockAdapter.java`, wiring, tests
    - Verify: Testcontainers: pending/applied match after update; lock held → inspect shows it;
      release clears it.

### Phase E — Shell and session

- [x] Task 13: Navigation registry and MainLayout
    - What: `NavigationRegistry` (four groups in order, 15 destinations incl. the new four,
      `requiredRole`), `MainLayout` (single `AppLayout`, `SideNav` per group filtered by role,
      header title/subtitle from the route, logical-DB `ComboBox`, Schema tools button, user menu +
      logout, vault-status footer), `SidebarProjectCard` with async git badges.
    - Files: `navigation/*`, `layout/*`, i18n keys, `AppArchitectureGuardrailTest.java`, tests
    - Verify: guardrail test (exactly one `AppLayout` subclass; registry metadata complete;
      no `EngineType ==` / `switch(engine)` in views); browserless `MainLayoutTest` (OPERATOR
      doesn't see ADMIN items).

- [x] Task 14: Session state, guards and background tasks
    - What: `ProjectSession` (`@VaadinSessionScope`), `ProjectRequiredGuard` (redirect to First
      launch), `BackgroundTasks` (executor → `UI.access`, progress indicator, cancellation on
      detach, `CoreException` → localized `Notification`), `DirtyTreeConfirmDialog` callback.
    - Files: `session/*`, `ui/BackgroundTasks.java`, `ui/DirtyTreeConfirmDialog.java`,
      `service/DirtyTreeConfirmationService.java`, tests
    - Verify: unit tests for `BackgroundTasks` (completes on UI via fake UI access, error mapping);
      browserless test: project route without project → First launch.

### Phase F — Screens (each: view + i18n + browserless test; ADMIN/OPERATOR enforced via
`@RolesAllowed`)

- [x] Task 15: First launch / project picker (mockup 10)
    - What: empty-state steps with copy-to-clipboard (`navigator.clipboard` via `executeJs`),
      `WorkspaceFolderPicker` (TreeGrid confined to workspace root, rejects escape/symlink
      escape), open/initialize project, import `liquibase.properties` from inside the project,
      async driver rescan, recent projects.
    - Files: `view/firstlaunch/*`, `ui/WorkspaceFolderPicker.java`, tests
    - Verify: browserless: open project → session has project → navigates to Overview; path
      outside root rejected; unsupported/secret keys from import reported.

- [x] Task 16: Drivers (mockup 8, ADMIN)
    - What: `Grid` of drivers/extensions (coordinates, sha256, valid, warning), async rescan,
      "isolation is not a sandbox" warning kept.
    - Files: `view/drivers/*`, tests
    - Verify: browserless with temp drivers dir; OPERATOR denied.

- [x] Task 17: Connections (mockup 6)
    - What: master-detail; capability-driven form variants (`EngineCapabilities` only);
      environments/protected flag via `EnvironmentService`; credential entry → vault (ADMIN only,
      `PasswordField` never echoed back); async test connection (+ SSH tunnel); import properties.
      Logical databases are added/renamed here too (TECH §15, Task 17 decisions).
    - Files: `view/connections/*`, tests; `engine/jdbc/JdbcConnectionTester.java` (+ test) and
      `config/CoreServiceConfiguration.java` for the tunnel-aware test (decided 2026-12-09)
    - Verify: browserless: form variant per capability; save writes `credentialRef` only (YAML has
      no secret); test-connection success/failure via fake `ConnectionTester`; OPERATOR read-only.

- [x] Task 18: Settings (vault, theme, users)
    - What: ADMIN vault unlock/lock with idle timeout; per-user light/dark toggle (Aura
      `color-scheme`) persisted on the user; ADMIN user management (create, disable, reset
      password, unlock, role); wrong-master-password detection in `EncryptedSecretStore.unlock`
      (TECH §6.2).
    - Files: `view/settings/*`, `service/ThemeService.java`,
      `liquibase-ui-store/.../vault/EncryptedSecretStore.java`, tests
    - Verify: browserless: wrong master password → typed error; theme persists across sessions;
      OPERATOR sees only the theme section.

- [x] Task 19: Overview matrix (mockup 1)
    - What: environment cards + `Grid` with dynamic environment columns built from
      `OverviewService.snapshot` (live statuses from `StatusService` per environment, run in
      parallel off-thread), legend chips, cell detail panel, refresh.
    - Files: `view/overview/*`, `presentation/MatrixRowMapper.java`, `ui/StatusChip.java`
      (decided 2026-12-10), tests
    - Verify: browserless with fake `DatabaseStateReader`: states render with the correct
      `StatusChip` variant; one unreachable env shows UNAVAILABLE without failing the page.

- [x] Task 20: Changelogs (mockup 2)
    - What: read-only DDL and DML lists from `ChangelogService.list`, gated/free and `extension`
      badges, validation result banner.
    - Files: `view/changelogs/*`, tests
    - Verify: browserless with a fixture changelog: entries, badges; no action buttons.

- [x] Task 21: Preview & Execute panel + route
    - What: `PreviewExecutePanel` reused by Tasks 22–24: `OperationPlanner.preview` (redacted SQL,
      fingerprint, expiry), `TypedConfirmationField` for protected environments, override
      reason, dirty-tree confirm, `ExecutionService.execute(plan, confirmed, observedFingerprint)`
      off-thread, result + audit id; copy/download SQL (redacted, `DownloadHandler`).
    - Files: `ui/PreviewExecutePanel.java`, `ui/TypedConfirmationField.java`, `view/preview/*`,
      `presentation/ExecutionGate.java`, tests
    - Verify: browserless: Execute disabled until preview; protected env requires exact name;
      stale fingerprint → typed error; audit actor = logged-in user (fake audit repo).

- [x] Task 22: Promote DDL (mockup 3)
    - What: target list by rank, `PromotionGateService.evaluate` gate rows with evidence,
      `ApprovalPolicy` chip ("Awaiting approval"), override with mandatory reason, embedded
      preview panel.
    - Files: `view/promote/*`, tests; `core/service/OperationPlanner.java` (`planPromotion`) and
      `ui/PreviewExecutePanel.java` (`setOnPreviewed`) with their tests (decided 2026-12-11)
    - Verify: browserless: blocked gate disables Promote; override without reason rejected;
      PASS → preview → execute path.

- [x] Task 23: Data fixes (mockup 4)
    - What: multi-select DML list, `planDmlUpdate`, run button label/count, preview panel.
    - Files: `view/datafixes/*`, tests; `core/service/OperationPlanner.java` (`planDmlUpdate` with
      a count), `core/service/StatusService.java` (tracking-table status),
      `engine/liquibase/preview/LiquibasePreviewSqlGenerator.java` and
      `engine/liquibase/execution/LiquibaseUpdateExecutor.java` (DML `update-count`), with their
      tests (decided 2026-12-11)
    - Verify: browserless: zero selection disables Run; selection count shown.

- [x] Task 24: Rollback (mockup 5)
    - What: method selector Tag/Count/Date → `RollbackService.planBy*`, scope rows with
      supported/unsupported, honesty footer, preview panel.
    - Files: `view/rollback/*`, tests; `core/service/RollbackService.java` (`scope`) with its test
      (decided 2026-12-11)
    - Verify: browserless: any unsupported row disables execute.

- [x] Task 25: Locks (mockup 7)
    - What: `LockService.inspect` per connection, release with typed confirmation on protected
      environments, audit.
    - Files: `view/locks/*`, tests
    - Verify: browserless with fake inspector/releaser: release blocked until typed name matches.

- [x] Task 26: Audit log (mockup 9)
    - What: lazy `Grid` from `AuditService.findByConnection`, outcome chips, detail panel,
      CSV/JSON download (formula-injection guard, redacted).
    - Files: `view/audit/*`, `presentation/AuditExportFormatter.java`, tests; i18n keys; capped
      off-thread window instead of a lazy `DataProvider`, `STARTED` outcome (decided 2026-12-11,
      TECH §15)
    - Verify: browserless + unit: `=cmd` cell is prefixed; JSON schemaVersion; no secrets in export.

- [x] Task 27: Schema tools (header secondary entry, FR-17)
    - What: diff and generate-changelog via `SchemaToolsService`; connections chosen from the
      project (no free-typed passwords); output path confined to project root; plan before
      generate.
    - Files: `view/schematools/*`, tests; i18n keys; `core/port/{SchemaToolsPort,DriftDetectionPort}.java`,
      `core/service/SchemaToolsService.java`, `engine/liquibase/tools/{LiquibaseSchemaToolsAdapter,
      LiquibaseDriftDetectionAdapter}.java` and `config/CoreServiceConfiguration.java`, with their
      tests (ConnectionId-based ports through the connection runtime; decided 2026-12-11, TECH §15)
    - Verify: browserless with fake port: output outside root rejected.

- [x] Task 28: Changeset authoring (FR-18)
    - What: 2-step wizard over `ChangesetAuthoringService` using the session project root;
      validation result shown.
    - Files: `view/authoring/*`, `service/ChangesetAuthoringService.java`, tests
    - Verify: existing `ChangesetAuthoringServiceTest` + browserless wizard test.

- [x] Task 29: Drift detection (FR-19)
    - What: manual drift check via `DriftDetectionService` against a chosen environment,
      report grid; no polling.
    - Files: `view/drift/*`, tests; i18n keys; `engine/liquibase/tools/LiquibaseDriftDetectionAdapter.java`
      with its test (parse Liquibase's real diff report; environment + baseline environment;
      decided 2026-12-11, TECH §15)
    - Verify: browserless with fake port; no scheduler in the view (guardrail kept).

### Phase G — Packaging and close-out

- [x] Task 30: Production build and dist
    - What: executable JAR (production frontend build already runs on every `package` since Task 5);
      `liquibase-ui-dist` drops jpackage/OS profiles and assembles JAR + LICENSE/NOTICE + run
      README; NOTICE updated (OpenJFX removed, Vaadin added).
    - Files: `liquibase-ui-app/pom.xml`, `liquibase-ui-dist/pom.xml`,
      `liquibase-ui-dist/src/main/jpackage/common/NOTICE` (moved to `src/main/dist/`), README text
    - Verify: `./mvnw clean package`; `java -jar liquibase-ui-dist/target/dist/*.jar`
      boots; `curl -sI /login` → 200; cold start ≤ 10 s to login page on a dev laptop.

- [x] Task 31: Architecture guardrails and full regression
    - What: ArchUnit in app (views must not import `liquibase..`, `java.sql..`, `org.h2..`,
      `io.github.liquibaseui.engine..` or `..store..` except in `config`); core/engine/store/cli
      tests forbid `com.vaadin..`, `org.springframework.security..`, `javafx..`; no
      `@RestController`/`@Controller` anywhere.
    - Files: `liquibase-ui-app/src/test/.../architecture/*`, `CoreArchitectureBoundaryTest.java`,
      `CliArchitectureBoundaryTest.java`; `EngineArchitectureBoundaryTest.java`,
      `StoreArchitectureBoundaryTest.java` and the `archunit` test dependency in
      `liquibase-ui-app/pom.xml` (decided 2026-12-12, TECH §15)
    - Verify: `./mvnw clean package` green (Docker available for Testcontainers); manual smoke:
      admin setup → unlock vault → add connection → open project → preview → execute on a local
      PostgreSQL container → audit entry shows the username.

---

## Edge cases and risks

| Risk / edge case                                                                   | Handling                                                                                                                                   |
|------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------|
| Spring Boot 4.0 → 4.1 + JUnit 6 bump breaks existing tests                         | Task 3 isolated; fix only compile/API breaks there; stop and ask if behaviour changes                                                      |
| Jackson 2 (store YAML, pinned 2.20) and Jackson 3 (Boot 4/Vaadin) on one classpath | Different groupIds coexist; store keeps its own `ObjectMapper`; verify in Task 3                                                           |
| Shared server turns JDBC drivers/extensions into server-side code                  | No in-app JAR upload; drivers dir operator-managed; UI keeps "not a sandbox" warning; ADMIN-only rescan                                    |
| Secrets leaking to the browser                                                     | Passwords only flow client→server; never bound to read-back fields; previews/exports go through `RedactionSanitizer`; logback masking kept |
| Vault locked or relocked by idle timeout mid-operation                             | Engine runtime fetches credential at operation start; typed `VAULT_LOCKED` error → notification with ADMIN hint                            |
| Concurrent executions on the same connection by two users                          | `InMemoryConnectionOperationLock` singleton (single node); second user gets typed "operation in progress"                                  |
| Two sessions editing the same `liquibase-ui.yaml`                                  | Atomic write kept; reload-before-save with modification-time check → conflict notification                                                 |
| Path traversal / symlink escape out of the workspace root                          | `WorkspaceFolderPicker` + server-side `toRealPath()` containment check; existing changelog containment rules unchanged                     |
| Long Liquibase calls blocking Vaadin requests                                      | Always `BackgroundTasks` + `@Push`; cancel on detach; bounded executor prevents thread exhaustion                                          |
| Security context missing on worker threads (audit actor wrong)                     | `DelegatingSecurityContextExecutorService`; test asserts actor                                                                             |
| Network exposure of an admin tool                                                  | Default bind 127.0.0.1; ADR-029 documents reverse proxy + TLS for remote use; secure session cookies                                       |
| Brute-force login                                                                  | Constant-time hash check + incremental delay; lockout is an open question                                                                  |
| First-admin race (two visitors on a fresh install)                                 | `createFirstAdmin` transactional check-and-insert in H2 (unique + count guard)                                                             |
| Vaadin production build needing Node in CI/offline                                 | `build-frontend` reuses the pre-built bundle while there are no frontend customizations (verified Task 5); adding any needs an ADR |
| Large matrices / audit logs                                                        | Lazy `DataProvider` for audit; matrix capped and paged per logical DB                                                                      |
| Removing JavaFX deletes untested behaviour                                         | Each screen task re-states the legacy behaviour in a browserless test; legacy code from `git show 25bd274`                                 |
| Hard safety rules (no drop-all, no tracking-table writes)                          | ArchUnit/grep checks in Task 31; lock release only via Liquibase API                                                                       |

## Test plan

- [x] AC1: The application starts with `java -jar` as a Spring Boot servlet application serving the
  Vaadin UI on the configured `server.address`/`server.port`, and no module contains JavaFX classes
  or dependencies.
    - Tested in: Task 4, Task 5, Task 30
    - How: grep for `javafx` returns nothing; `java -jar` + `curl -sI` → 200.
- [x] AC2: The build uses Vaadin 25.3.7, Spring Boot 4.1.x and Java 25 (enforced), and
  `./mvnw clean package` produces a production-mode executable JAR without requiring Node.js.
    - Tested in: Task 3, Task 30
    - How: enforcer rule fails on another JDK; dependency tree shows versions; production build
      green.
- [x] AC3: Every route except login (and setup while no user exists) requires authentication;
  unauthenticated access redirects to the login view.
    - Tested in: Task 9
    - How: `SecurityConfigurationTest` with spring-security-test.
- [x] AC4: On a fresh install the first visitor creates the initial ADMIN; afterwards the setup
  route is denied.
    - Tested in: Task 7, Task 9
    - How: core service test (zero users vs one user) + browserless `SetupViewTest`.
- [x] AC5: User passwords are stored only as Argon2id hashes and never logged.
    - Tested in: Task 8
    - How: store test reads raw H2 row; log-capture test asserts no plaintext.
- [x] AC6: Only ADMIN can edit connections and credentials, rescan drivers, manage the vault and
  manage users; OPERATOR is denied those views and actions.
    - Tested in: Task 9, Task 13, Task 16, Task 17, Task 18
    - How: browserless tests logged in as OPERATOR assert access denied / read-only controls.
- [x] AC7: The vault is shared server-wide and unlocked by an ADMIN; operations needing credentials
  fail with a typed error while it is locked; secret values are never sent to the browser.
    - Tested in: Task 10, Task 18
    - How: engine runtime test with locked vault; browserless test asserts password fields are empty
      after save.
- [x] AC8: The sidebar shows the Workspace, Operations, Environment and Setup groups with
  destinations in registry order inside a single `AppLayout`; Schema tools is reachable from the
  header.
    - Tested in: Task 13
    - How: `AppArchitectureGuardrailTest` + `MainLayoutTest`.
- [x] AC9: Without an open project, project-scoped routes redirect to First launch, and projects can
  be opened only inside the configured workspace root.
    - Tested in: Task 14, Task 15
    - How: browserless navigation test; picker test with `../` and symlink escape.
- [x] AC10: Each user session has its own open project; two users can work on different projects
  concurrently.
    - Tested in: Task 14
    - How: browserless test with two sessions asserting independent `ProjectSession`.
- [x] AC11: The Overview matrix shows per-environment changeset states derived from live
  `DATABASECHANGELOG` data.
    - Tested in: Task 12, Task 19
    - How: Testcontainers status test + browserless matrix test with fake reader.
- [x] AC12: The Changelogs screen lists DDL and DML changesets read-only.
    - Tested in: Task 20
    - How: browserless test with fixture changelog; asserts no action buttons.
- [x] AC13: Execute is enabled only after previewing the current fingerprinted plan; protected
  environments additionally require the typed connection name; execution runs through
  `ExecutionService` under `ConnectionOperationLock`, and the audit entry records the logged-in
  username.
    - Tested in: Task 11, Task 21
    - How: browserless gate tests; Testcontainers execute; fake audit repository asserts actor.
- [x] AC14: Promote DDL shows promotion-gate rows and approval state; a blocked gate disables
  Promote unless an override with a reason is given.
    - Tested in: Task 22
    - How: browserless test with blocked and passing gate results.
- [x] AC15: Data fixes previews and runs selected DML changesets; Rollback by tag, count or date is
  blocked when any scoped row is unsupported.
    - Tested in: Task 23, Task 24
    - How: browserless tests for selection count and unsupported rows.
- [x] AC16: Locks can be inspected and released only through Liquibase, with typed confirmation on
  protected environments.
    - Tested in: Task 12, Task 25
    - How: Testcontainers lock test; browserless typed-confirmation test; grep for tracking-table
      SQL.
- [x] AC17: The Audit log lists events and exports CSV (formula-injection safe) and JSON, both
  redacted.
    - Tested in: Task 26
    - How: unit tests on `AuditExportFormatter`; browserless download test.
- [x] AC18: JDBC and Liquibase work never runs on a Vaadin request thread; results arrive via server
  push and the UI stays interactive with visible progress.
    - Tested in: Task 14, Task 21
    - How: `BackgroundTasks` unit test; ArchUnit rule that views call services only through
      `BackgroundTasks` for engine-backed services.
- [x] AC19: A dirty Git working tree requires confirmation in a dialog before any execute.
    - Tested in: Task 14, Task 21
    - How: browserless test with fake `GitStatusPort` (confirm and cancel).
- [x] AC20: Schema tools, Changeset authoring and Drift detection are reachable and functional, and
  their outputs are confined to the project root.
    - Tested in: Task 27, Task 28, Task 29
    - How: browserless tests with fake ports; path-escape rejection tests.
- [x] AC21: Each user can switch between light and dark Aura themes, the choice persists, and colors
  follow the mockup design tokens.
    - Tested in: Task 5, Task 18
    - How: browserless theme toggle test; stylesheet token test against the legacy palette values.
- [x] AC22: All user-visible strings come from `i18n/messages_en.properties` through the
  `I18NProvider`.
    - Tested in: Task 5, Tasks 15–29
    - How: `MessagesI18nProviderTest`; test that fails on missing keys for each view's key set.
- [x] AC23: `core`, `engine`, `store` and `cli` have no Vaadin, Spring Security or JavaFX
  dependencies, and app views do not import Liquibase, JDBC, H2, engine or store types.
    - Tested in: Task 31
    - How: ArchUnit + existing boundary tests.
- [x] AC24: Existing safety invariants hold: no drop-all, no direct writes to tracking tables, no
  bundled drivers, isolated `Driver.connect()`, redaction of secrets.
    - Tested in: Task 10, Task 11, Task 12, Task 31
    - How: engine tests + grep/ArchUnit; dist JAR inspected for JDBC driver classes.

## Open questions

> Resolved 2026-12-08 — see [TECH.md §15](./TECH.md).

1. **Exact versions:** use the latest Spring Boot **4.1.x** patch and a Temurin **25.0.x** JDK
   — do you want a pinned `.sdkmanrc` / toolchain file, or just the enforcer range `[25,26)`?
2. **Bind address default:** `127.0.0.1` (safe default, reverse proxy for remote) or `0.0.0.0`?
3. **Health endpoint:** AGENTS.md forbids Actuator. Should a shared server expose
   `/actuator/health` (unauthenticated, no details) for ops, or stay without it?
4. **Login lockout:** incremental delay only, or lock the account after N failures (needs ADMIN
   unlock)?
5. **Vault auto-unlock:** besides manual ADMIN unlock, allow a master password from an env var /
   file at startup (convenient for restarts, weaker at rest)?
6. **Driver JAR upload:** confirm "operator-managed drivers dir, no upload in UI".
7. **`.cursor/` mirror:** should Task 2 also update `.cursor/commands` / rules, or only the
   Claude/AGENTS docs?
8. **Logical database selector** in the header is hard-coded today (`orders`, `billing`):
   derive it from the project descriptor's logical databases — confirm.
