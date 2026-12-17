# Technical Specification — liquibase-ui (v7 / Vaadin shared server)

| Field       | Value                                                      |
|-------------|------------------------------------------------------------|
| Version     | docs/v7 — JavaFX → Vaadin 25 shared multi-user server      |
| Builds on   | [docs/v6/TECH.md](../v6/TECH.md)                           |
| Source PRD  | [PRD.md](./PRD.md)                                         |
| Plan        | [PLAN.md](./PLAN.md)                                       |
| Decisions   | [ADR-028](../adr/ADR-028.md), [ADR-029](../adr/ADR-029.md) |
| Visual spec | [docs/mockups/](../mockups/)                               |

TECH is the implementation authority for v7. If PLAN.md and this file disagree, this file wins and
the disagreement is flagged to the user.

---

## 1. Stack and versions

| Component        | Version / choice                                                     | Notes                                                              |
|------------------|----------------------------------------------------------------------|--------------------------------------------------------------------|
| Java             | 25 (`maven.compiler.release=25`)                                     | `maven-enforcer-plugin` `requireJavaVersion` `[25,26)`; no `.sdkmanrc` |
| Spring Boot      | **4.1.x**, latest patch at Task 3 (was 4.0.0)                        | Vaadin 25.3 requires Boot ≥ 4.1                                    |
| Vaadin           | **25.3.7** (`com.vaadin:vaadin-bom` import, `vaadin-spring-boot-starter`) | Flow only; no Hilla/React views                                 |
| Theme            | Vaadin **Aura**, light + dark                                        | Tokens mirror the 69 legacy `-color-*` tokens (§11)                |
| Spring Security  | via Boot 4.1 BOM (`spring-boot-starter-security`)                    | `VaadinSecurityConfigurer`                                         |
| Actuator         | via Boot 4.1 BOM (`spring-boot-starter-actuator`)                    | Only `health`, no details (§5.6)                                   |
| Liquibase        | 4.32.0 (unchanged, ADR-004 policy)                                   |                                                                    |
| H2               | 2.4.240 (unchanged)                                                  | audit + new `users` database                                       |
| Jackson 2        | Managed by the Spring Boot BOM (2.21.8 with Boot 4.1.3) for `store`  | Boot BOM is imported first, so it wins over the root `jackson.version` property; coexists with Jackson 3 (`tools.jackson`, different groupId) |
| argon2-jvm       | 2.12 (unchanged)                                                     | Vault KDF and user password hashes                                 |
| JUnit            | JUnit 6 line managed by Boot 4.1 (was 5.13.4)                        | Required by `browserless-test-junit6`                              |
| UI tests         | `com.vaadin:browserless-test-junit6` (Apache-2.0 since Vaadin 25.1)  | Exact coordinates confirmed in Task 3                              |
| Other tests      | `spring-boot-starter-test`, `spring-security-test`, ArchUnit 1.4.1, Testcontainers 1.21.3 |                                               |
| Frontend build   | `vaadin-maven-plugin` `prepare-frontend` + `build-frontend` on every `package` | Uses Vaadin's pre-built production bundle, so no Node while the app has no frontend customizations (§13) |
| Removed          | `org.openjfx:javafx-controls`, `javafx-fxml`, `javafx.version`, jpackage |                                                                |

Rule: version numbers live in the root `pom.xml` only. Modules never declare versions for BOM-managed
artifacts.

---

## 2. Module responsibilities (delta from v6)

| Module                | v7 change                                                                                                                                     |
|-----------------------|-----------------------------------------------------------------------------------------------------------------------------------------------|
| `liquibase-ui-core`   | Adds `domain/user/*`, ports `UserAccountRepository`, `PasswordHasher`, `ConnectionDescriptorLookup`, service `UserAccountService`, new `ErrorCode`s. Still Spring-, Vaadin-, JavaFX-free. |
| `liquibase-ui-engine` | Adds the Liquibase runtime that resolves a `ConnectionId` to a live `Database` (`engine/runtime`), plus real preview, update, status and lock adapters behind the existing seams. |
| `liquibase-ui-store`  | Adds `store/user/H2UserAccountRepository`, `Argon2PasswordHasher`. Existing stores keep their `Path` constructors; the app stops relying on their `user.home` defaults. `EncryptedSecretStore` gets a wrong-password check (§6.2). |
| `liquibase-ui-cli`    | Unchanged in `src/main`. Boundary test also forbids `com.vaadin..` and `org.springframework.security..`. |
| `liquibase-ui-app`    | JavaFX shell removed and replaced by the Vaadin server (§3–§12).                                                                                    |
| `liquibase-ui-dist`   | jpackage and OS profiles removed. It assembles the executable JAR, LICENSE, NOTICE and a run README (§13).                                       |

Dependency direction is unchanged: `app → core, engine, store`; `engine → core`; `store → core`;
`cli → core, engine, store`. Only `app` contains Spring configuration for the server.

---

## 3. Runtime and bind model

- Entry point: `io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication`
  (`@SpringBootApplication(scanBasePackages = "io.github.liquibaseui.app")`, standard
  `SpringApplication.run`, servlet web application type). It replaces `LiquibaseUiLauncher`,
  `LiquibaseUiFxApplication` and `LiquibaseUiSpringApplication`. Core, engine and store classes
  are wired explicitly in `config/*` and are **not** component-scanned.
- `AppShell implements AppShellConfigurator`: `@Push` (§8), Aura stylesheet
  (`@StyleSheet(Aura.STYLESHEET)` plus `styles/liquibase-ui.css`), page title "Liquibase UI", no
  PWA. Exact Aura annotation/constant names are checked against the Vaadin 25.3 API in Task 5.
- Default bind: **`server.address=127.0.0.1`**, **`server.port=8080`**. Network-wide exposure is a
  deliberate operator choice (`server.address=0.0.0.0`) behind a TLS reverse proxy (ADR-029).
- `server.forward-headers-strategy=native` so redirects and secure cookies work behind the proxy.
- `vaadin.launch-browser=false`. Production mode comes from the `build-frontend` step that runs on
  every `package` (§13).
- No `@RestController`, `@Controller`, Spring MVC handler or OpenAPI. The HTTP surface is the
  Vaadin servlet, its static resources, Spring Security's login processing and `/actuator/health`.

### 3.1 `application.yaml` defaults

```yaml
server:
  address: 127.0.0.1
  port: 8080
  forward-headers-strategy: native
  servlet:
    session:
      timeout: 30m
      cookie:
        http-only: true
        same-site: lax
        secure: false          # set true when served through the TLS proxy
spring:
  application:
    name: liquibase-ui
  main:
    banner-mode: off
vaadin:
  launch-browser: false
management:
  endpoints:
    access:
      default: none
    web:
      exposure:
        include: health
  endpoint:
    health:
      access: read-only
      show-details: never
liquibase-ui:
  data-dir: ${user.home}/.liquibase-ui
  workspace-root: ${user.home}/liquibase-ui-workspace
  vault-idle-timeout: 15m
  executor:
    threads: 8
    queue-capacity: 64
  login:
    delay-after-failures: 3
    max-delay: 60s
    lock-after-failures: 10
    last-admin-lock-duration: 15m
```

Property names under `management.*` are verified against Spring Boot 4.1 in Task 5.

### 3.2 `LiquibaseUiProperties`

`@ConfigurationProperties("liquibase-ui")` record, `@Validated`:

| Property             | Type       | Default                           | Validation at startup                                   |
|----------------------|------------|-----------------------------------|---------------------------------------------------------|
| `dataDir`            | `Path`     | `~/.liquibase-ui`                 | Created if missing; POSIX `rwx------` where supported    |
| `workspaceRoot`      | `Path`     | `~/liquibase-ui-workspace`        | Must exist and be a directory; stored as `toRealPath()` |
| `vaultIdleTimeout`   | `Duration` | `15m`                             | `> 0`                                                   |
| `executor.threads`   | `int`      | `8`                               | `1..64`                                                 |
| `executor.queueCapacity` | `int`  | `64`                              | `≥ 0`                                                   |
| `login.*`            | see §5.4   | see §3.1                          | positive values                                         |

Startup fails fast with a clear message if validation fails.

---

## 4. Data directory

Default `~/.liquibase-ui` keeps existing installs working: the vault, recent projects and drivers
are reused unchanged.

```text
<data-dir>/
├── vault.enc                  # EncryptedSecretStore (server-wide), existing file name
├── audit.mv.db                # H2AuditRepository: first wired in v7 (the JavaFX app never instantiated it)
├── users.mv.db                # NEW: H2UserAccountRepository, owner-only perms
├── recent-projects.txt        # RecentProjectsStore (server-wide list, filtered to workspace root)
├── ui-preferences.properties  # UiPreferencesStore: legacy desktop theme; not read in v7 (theme is per user)
├── drivers/                   # operator-managed JDBC driver JARs
├── extensions/                # operator-managed Liquibase extension JARs
└── logs/liquibase-ui.log      # NEW: rolling file log
```

All paths come from `LiquibaseUiProperties.dataDir`. No app code calls
`System.getProperty("user.home")` or `user.dir` except the `application.yaml` defaults. The store
classes keep their `user.home` default constructors for the CLI, but the app always passes paths.

---

## 5. Security

### 5.1 Configuration

`security/SecurityConfiguration` (`@EnableWebSecurity`) builds the `SecurityFilterChain` with
`VaadinSecurityConfigurer`:

- Login view: `LoginView` at route `login` (`@AnonymousAllowed`). Logout goes to `/login`, and
  invalidates the HTTP session and the Vaadin session.
- `/actuator/health` is permitted anonymously. Every other request needs authentication.
- `SetupView` (route `setup`) is `@AnonymousAllowed`. Its `BeforeEnterObserver` and
  `FirstAdminSetupGuard` reroute to `login` once any user exists, and the service call itself
  re-checks this (§5.3).
- Views use `@RolesAllowed("ADMIN")` or `@PermitAll` (ADMIN + OPERATOR). Vaadin's view access
  checker enforces these on navigation. ADMIN-only **actions** inside shared views also check the
  role server-side, because hidden buttons are not a security boundary.
- Session fixation protection: `changeSessionId` (Spring default), kept explicitly.
- CSRF: Vaadin's own protection, as configured by `VaadinSecurityConfigurer`.
- Role mapping: `Role.ADMIN → ROLE_ADMIN`, `Role.OPERATOR → ROLE_OPERATOR`. No role hierarchy.
  ADMIN-or-OPERATOR screens use `@PermitAll`, because only those two roles exist.

### 5.2 Users (core)

```text
UserAccount(UserId id, String username, String passwordHash, Role role, boolean enabled,
            String themeId, int failedLoginCount, Instant lastFailedLoginAt, Instant lockedUntil)
Role { ADMIN, OPERATOR }
UserId(UUID value)
```

- `username`: `^[a-z0-9][a-z0-9._-]{2,31}$`, stored lower-case, unique (case-insensitive).
- Password policy: 12–128 characters, not equal to the username. No composition rules.
- `themeId`: `light` | `dark`, default `light`.
- `lockedUntil`: `null` = not locked, a future instant = timed lock, `Instant.MAX` = locked until
  an ADMIN unlocks the account.
- Ports: `UserAccountRepository` (`count`, `findByUsername`, `findById`, `findAll`, `insert`,
  `update`, `insertFirstAdmin` atomic check-and-insert), `PasswordHasher` (`hash(char[])`,
  `verify(String hash, char[])`; both wipe the array).
- `UserAccountService`: `createFirstAdmin` (only when count = 0), `createUser`, `disable`,
  `enable`, `unlock`, `resetPassword`, `changeRole`, `changeTheme`, `recordLoginSuccess`,
  `recordLoginFailure`, `loginDecision`. The last enabled ADMIN cannot be disabled, demoted or
  removed.

**Note:** compared with PLAN Task 7, `UserAccount` also has the three lockout fields, and Task 7
adds the extra `ErrorCode`s from §14. Both come from the decision on open question 4.

### 5.3 First ADMIN

- `FirstAdminSetupGuard.isSetupOpen()` = `userAccountService.count() == 0`.
- `UserAccountRepository.insertFirstAdmin` runs one H2 transaction: `SELECT COUNT(*) … FOR UPDATE`
  equivalent (table lock), insert only when zero, otherwise `CoreException(SETUP_ALREADY_COMPLETED)`.
  This settles the race when two visitors open a fresh install at once.
- After a successful setup the user is redirected to `login`. There is no auto-login.

### 5.4 Login throttling and lockout

`UserAccountDetailsService` is backed by `UserAccountService`. An `AuthenticationProvider` wraps the
standard flow:

1. Unknown username: run a dummy Argon2 verify (constant cost) and fail with the generic message.
2. Account `lockedUntil` in the future, or `Instant.MAX`: fail with the generic message without
   checking the password. Server logs record the reason; the UI does not reveal it.
3. Throttle: after `login.delay-after-failures` (3) consecutive failures, the next attempt is
   accepted no earlier than `lastFailedLoginAt + min(2^(n-3) s, login.max-delay)`. Earlier attempts
   are rejected with the generic message, without checking the password, and do not count as
   failures. **Request threads never sleep.**
4. At `login.lock-after-failures` (10) consecutive failures the account locks:
   - normal accounts: `lockedUntil = Instant.MAX`, so an ADMIN must unlock;
   - the **last enabled ADMIN**: `lockedUntil = now + login.last-admin-lock-duration` (15 m), so the
     server can never lock out every admin.
5. A successful login resets `failedLoginCount` and `lastFailedLoginAt`.

Failures and locks are audit-logged at server-log level with the username only, never the password.

### 5.5 Password hashing

`store/user/Argon2PasswordHasher`: argon2-jvm Argon2id, encoded PHC string (parameters and salt
embedded). Parameters follow the OWASP baseline: memory 19 MiB (19456 KiB), iterations 2,
parallelism 1. `verify` is constant-time through argon2-jvm. Hashes and passwords are never logged;
logback masking stays in place (§12).

### 5.6 Actuator

Only the `health` endpoint is exposed (`/actuator/health`), anonymous, `show-details: never`. Every
other endpoint is disabled via `management.endpoints.access.default=none`. No custom health
indicators touch target databases.

### 5.7 Acting user

`security/AuthenticatedUserProvider implements OsUserProvider` returns the authenticated username
from `SecurityContextHolder`, or `"system"` when there is none (startup tasks). Background work gets
the context through `DelegatingSecurityContextExecutorService` (§8), so audit entries carry the
logged-in user (AC13). The `OsUserProvider` Javadoc becomes "acting user"; the type name is
unchanged.

---

## 6. Vault

### 6.1 Model

- One `EncryptedSecretStore(dataDir/vault.enc, clock)` singleton bean, shared by every session.
- **Unlock is manual, by an ADMIN, in Settings → Vault**, after every server start. The master
  password is never stored in config, environment variables or files (ADR-029).
- `SecretStore.unlock(masterPassword, vaultIdleTimeout)`. Idle timeout default 15 m, measured from
  the last access by **any** user (store behaviour today). An ADMIN can lock it manually.
- The vault-status footer in `MainLayout` shows locked/unlocked to everyone. Only ADMINs see the
  unlock action. Status refreshes on navigation and when an operation fails with `VAULT_LOCKED`.
- Passwords entered in `PasswordField`s go straight to `SecretStore.put` and the field is cleared.
  No secret is ever bound to a field that is sent back to the browser (AC7).

### 6.2 Typed errors (store/engine gap)

Today `EncryptedSecretStore` throws `IllegalStateException("Vault is locked")` and does **not**
detect a wrong master password at unlock time: decryption only fails later. v7 needs:

1. **Wrong password at unlock**: when the vault already holds entries, `unlock` decrypts a
   verifier (an existing entry, or a dedicated verifier entry written at first unlock) and throws
   `CoreException(VAULT_PASSWORD_INVALID)` without changing state if that fails. This is the
   "only if needed" store change PLAN allows for `EncryptedSecretStore`. It lands in **Task 18**
   (Settings vault unlock, whose Verify needs "wrong master password → typed error"). Task 18's
   file list therefore also includes `EncryptedSecretStore.java` and its test.
2. **Locked at use**: `LiquibaseConnectionRuntime` checks `secretStore.isUnlocked()` before
   `get` and throws `CoreException(VAULT_LOCKED)`. No store change needed.

---

## 7. Session model and navigation

### 7.1 Per-session state

- `session/ProjectSession` (`@VaadinSessionScope` Spring bean): open `Project`, its real root
  `Path`, selected `LogicalDatabaseId`, selected `ConnectionId`. Each browser session has its own
  instance (AC10).
- `session/OpenProjectRegistry` (singleton): server-wide `ConnectionId → (projectRoot,
  DatabaseConnection)` used by the engine runtime through the core port `ConnectionDescriptorLookup`.
  Entries are reference-counted per Vaadin session. They are added when a session opens a project
  and released when it closes the project or the session is destroyed (`SessionDestroyListener`).
- `session/ProjectRequiredGuard`: a `BeforeEnterListener` registered via
  `VaadinServiceInitListener`. Project-scoped routes (`NavDestination.projectScoped = true`)
  reroute to First launch when `ProjectSession` has no project (AC9).
- Two sessions may open the same project. `liquibase-ui.yaml` writes stay atomic, last writer wins.
  Before saving, the view compares the file's modification time with the one loaded. On mismatch it
  shows a conflict notification and reloads, with no silent overwrite.

### 7.2 Navigation registry

v6 §1.1 contract, v7 form:

```text
NavDestination
├── id: stable string key
├── group: WORKSPACE | OPERATIONS | ENVIRONMENT | SETUP
├── placement: SIDEBAR | HEADER
├── labelKey: i18n key
├── viewClass: Class<? extends Component> (@Route)
├── requiredRole: Optional<Role>        # empty = any authenticated user
├── projectScoped: boolean
└── mockupRef: Optional<String>          # path under docs/mockups/
```

15 destinations, registry order (14 sidebar + 1 header):

| Group       | Destination (route)                 | Role     | Project-scoped | Mockup                |
|-------------|-------------------------------------|----------|----------------|-----------------------|
| WORKSPACE   | Overview (`overview`)               | any      | yes            | `1.overview.png`      |
| WORKSPACE   | Changelogs (`changelogs`)           | any      | yes            | `2.changelogs.png`    |
| WORKSPACE   | Changeset authoring (`authoring`)   | any      | yes            | —                     |
| WORKSPACE   | Schema tools (`schema-tools`) — **HEADER** | any | yes          | —                     |
| OPERATIONS  | Promote DDL (`promote`)             | any      | yes            | `3.promote-ddl.png`   |
| OPERATIONS  | Data fixes (`data-fixes`)           | any      | yes            | `4.data-fixes.png`    |
| OPERATIONS  | Rollback (`rollback`)               | any      | yes            | `5.rollback.png`      |
| OPERATIONS  | Preview & Execute (`preview`)       | any      | yes            | —                     |
| ENVIRONMENT | Connections (`connections`)         | any (edit: ADMIN) | yes   | `6.connections.png`   |
| ENVIRONMENT | Locks (`locks`)                     | any      | yes            | `7.locks.png`         |
| ENVIRONMENT | Drift detection (`drift`)           | any      | yes            | —                     |
| SETUP       | Drivers (`drivers`)                 | ADMIN    | no             | `8.drivers.png`       |
| SETUP       | Audit log (`audit`)                 | any      | yes            | `9.auditlog.png`      |
| SETUP       | First launch (`` — root)            | any      | no             | `10.firstlaunch.png`  |
| SETUP       | Settings (`settings`)               | any (sections by role) | no | —                 |

`login` and `setup` are outside `MainLayout` and outside the registry (17 routes in total).
Destinations without a mockup use the existing component vocabulary only (header, cards, grid,
status chips) and add no new layout pattern (ADR-028). `SideNav` items are filtered by
`requiredRole`, and empty groups are hidden.

### 7.3 `MainLayout`

Exactly one `AppLayout` subclass in `app` (guardrail):

- Drawer: brand, `SidebarProjectCard` (project name, branch, dirty badge, loaded async through
  `BackgroundTasks` from `GitStatusPort`), one `SideNav` per group, vault-status footer.
- Navbar: `DrawerToggle`, `PageHeader` (title/subtitle from the current destination's i18n keys),
  logical-database `ComboBox` (items from the open project's `LogicalDatabase`s, not hard-coded),
  Schema tools button, user menu (username, role, logout).
- Implements `AfterNavigationObserver` to update the header.

---

## 8. Threading, background work and push

- `config/ExecutionConfiguration`: `ThreadPoolExecutor(threads, threads, …,
  ArrayBlockingQueue(queueCapacity), named threads "lbui-worker-%d", AbortPolicy)`, wrapped in
  `DelegatingSecurityContextExecutorService`. Bean `destroyMethod` does a graceful shutdown: stop
  intake, await 30 s, then `shutdownNow`.
- `ui/BackgroundTasks`: `run(Component owner, Callable<T> work, Consumer<T> onSuccess)` (plus
  variants). It submits to the executor, shows progress on the owner, and delivers the result with
  `UI.access`. On owner detach it cancels the `Future`. It maps `CoreException(code)` to a localized
  `Notification` (`error.<code>` keys) and `RejectedExecutionException` to `error.server-busy`.
  The UI thread never blocks on `Future.get`.
- `@Push` on `AppShell`, `PushMode.AUTOMATIC`, transport `WEBSOCKET_XHR` (works behind proxies
  that pass WebSocket upgrades, and falls back otherwise).
- Rule (ArchUnit, AC18): views call engine-backed core services (`ExecutionService`,
  `OperationPlanner`, `StatusService`, `OverviewService`, `LockService`, `RollbackService`,
  `PromotionGateService`, `SchemaToolsService`, `DriftDetectionService`, `ConnectionService` test)
  only from lambdas passed to `BackgroundTasks`. In practice the rule is that view classes must not
  call these services directly in constructors or listeners; they go through small
  `presentation`/`ui` helpers. The exact rule is set in Task 31.
- No schedulers or polling in views (v5 guardrail kept). Drift is manual.

---

## 9. Engine runtime (real data)

### 9.1 `ConnectionDescriptorLookup` (core port)

`Optional<ResolvedConnection> resolve(ConnectionId)` → `(Path projectRoot, DatabaseConnection)`.
It is implemented by `app/session/OpenProjectRegistry`. When it is empty, the engine throws
`CoreException(VALIDATION_FAILED, "connection not open in any project")`.

### 9.2 `engine/runtime/LiquibaseConnectionRuntime`

One connection per operation, closed afterwards. There is no pooling in v7.

1. Resolve the descriptor (§9.1).
2. Credential: `secretStore.isUnlocked()` or `VAULT_LOCKED`. `get(credentialRef)`, then wipe the
   `char[]` after use.
3. Driver: `ArtifactRegistry` → `IsolatedArtifactClassLoader` → `Driver` instance →
   `driver.connect(url, props)`. **Never `DriverManager`.**
4. Optional SSH tunnel via `JschSshTunnelGateway` (closed with the operation).
5. Liquibase `Database` via `DatabaseFactory.findCorrectDatabaseImplementation(new
   JdbcConnection(conn))`.
6. The thread-context classloader is set to the isolated loader for the call and restored in
   `finally`.
7. All failures go through `ConnectionFailureClassifier` → `CoreException`. URL user-info and
   secrets are redacted (`RedactionSanitizer`) in messages and logs.

### 9.3 Adapters behind existing seams

| Seam (existing)                                   | v7 implementation                                                    | Task |
|---------------------------------------------------|----------------------------------------------------------------------|------|
| `PreviewSqlGenerator`                             | `LiquibasePreviewSqlGenerator` (update-sql; tracking-table DDL/DML scoped) | 11 |
| `UpdateSqlMigrationEngine.UpdateExecutor` (+ `TagWriter`) | `LiquibaseUpdateExecutor`: update, update-count, rollback by tag/count/date | 11 |
| `PreviewMigrationEngine` / `UpdateSqlMigrationEngine` | Wired as beans with the above                                    | 11   |
| `LiquibaseDatabaseStateReader` status/history suppliers (incl. `ScopedStatusSupplier`, `ScopedHistorySupplier`) | `LiquibaseStatusSuppliers` | 12 |
| `LockService.LockInspector` / `LockReleaser`      | `LiquibaseLockAdapter` (Liquibase `LockService` / `releaseLocks` command) | 12 |

All adapters use Liquibase command/APIs only. They never write SQL against `DATABASECHANGELOG*`
(AC24).

---

## 10. Workspace root and paths

- `workspaceRoot` is resolved once with `toRealPath()`.
- `ui/WorkspaceFolderPicker`: a lazy `TreeGrid` of directories under the root. Hidden folders are
  shown greyed, and symlinks that resolve outside the root are hidden.
- Server-side containment check for every path that comes from the UI (picker selection, recent
  project, Schema tools output, authoring target, properties import):
  `candidate.toRealPath()` (or the real path of its existing parent for new files)
  `.startsWith(root)`. Otherwise `CoreException(PATH_OUTSIDE_ROOT)`.
- Project-relative outputs (Schema tools, authoring) apply the same check against the **project
  root**.
- `ChangesetAuthoringService` and `DirtyTreeConfirmationService` take the project root from
  `ProjectSession` and never from `user.dir`.

### 10.1 Git layout

- Git access is read-only through `GitStatusPort` / `JGitGitStatusAdapter`. The app never clones,
  pulls, commits or pushes (NG-V7e).
- `JGitGitStatusAdapter` finds the repository with JGit `findGitDir`, starting at the project root
  and walking up, so the nearest `.git` wins. Two layouts are supported:
  - one repository per project folder;
  - one repository at the workspace root (or any parent folder) holding several projects, for
    centralized migration GitOps.
- Status is always scoped to the project root (`status(root, List.of(root))` in `MainLayout` and
  `DirtyTreeConfirmationService`). In a shared repository, the uncommitted badge and the AC19
  dirty-tree confirmation count only changes inside that project's folder.
- The branch badge shows the repository's branch. All projects in a shared repository share it.
- A nested `.git` inside a project folder overrides a workspace-level repository for that project.
- `data-dir` (vault, audit, users) is outside the workspace and is never part of a project
  repository.

---

## 11. UI: theme, components, i18n

### 11.1 Theme

- `src/main/resources/META-INF/resources/styles/liquibase-ui.css` (a static resource loaded with
  `@StyleSheet("styles/liquibase-ui.css")`, so it needs no frontend bundling): maps the 69 legacy
  `-color-*` tokens (from
  `css/theme-light.css` and `css/theme-dark.css` at commit `25bd274`) to Aura custom properties
  (`--aura-*` where a semantic match exists) or to `--lbui-*` custom properties otherwise. Light
  values sit under `:root`, dark values under the Aura dark color-scheme selector.
- No inline colors in Java. Components use theme variants, utility classes or `--lbui-*` classes.
- Per-user theme: `UserAccount.themeId`. It is applied on login and on change, through Vaadin's
  color-scheme API (`Page`/`ColorScheme`, verified against 25.3 in Task 18). `ThemeService` becomes
  a thin service over `UserAccountService.changeTheme` with no `Scene` dependency.
- Token test (AC21): parse the stylesheet and assert every legacy token value appears in its mapped
  property for both schemes.

### 11.2 Reusable components (`app.ui`)

`StatusChip` (one variant per `ChangesetState` / outcome, colors from tokens),
`TypedConfirmationField`, `PreviewExecutePanel`, `WorkspaceFolderPicker`, `DirtyTreeConfirmDialog`,
`BackgroundTasks`. Views are `Composite`/layout subclasses of at most about 200 lines; larger
sections are extracted.

### 11.3 i18n

- `i18n/MessagesI18nProvider implements I18NProvider` reads `i18n/messages*.properties` (UTF-8),
  `getProvidedLocales() = [Locale.ENGLISH]`. A missing key returns `!key!` and logs a warning.
- Views use `getTranslation(key, args…)`. There are no hard-coded user-facing strings in Java.
- Key conventions: `nav.<id>`, `view.<id>.title|subtitle|…`, `action.*`, `error.<ERROR_CODE>`,
  `setup.*`, `login.*`, `settings.*`.
- Test (AC22): each view's key set is present in `messages_en.properties`. Missing keys fail the
  build.

---

## 12. Logging

`logback-spring.xml` keeps the existing masking pattern (passwords, secrets, tokens, JDBC
user-info) and adds a `RollingFileAppender` at `<data-dir>/logs/liquibase-ui.log`, size-and-time
based (10 MB per file, 14 files, 200 MB cap). The data dir is read with `<springProperty
name="dataDir" source="liquibase-ui.data-dir"/>`. Usernames may be logged; passwords, hashes and
vault contents never are.

---

## 13. Packaging and distribution

- `liquibase-ui-app`: `spring-boot-maven-plugin` `repackage` produces the executable JAR.
  `vaadin-maven-plugin` runs `prepare-frontend` and `build-frontend` on **every** `package`, so every
  JAR runs in production mode. A Vaadin 25 JAR built without `build-frontend` falls into
  development mode and fails to start, because `vaadin-dev-server` is not packaged.
- No Node: the app has no frontend customizations (Flow views only; styles are static resources), so
  `build-frontend` reuses Vaadin's pre-built production bundle (`vaadin-prod-bundle`) and reports
  "A production mode bundle build is not needed". Adding custom frontend code (TypeScript, npm
  packages, `src/main/frontend` styles) would make the build download Node; that needs an ADR first.
- `prepare-frontend` writes `liquibase-ui-app/src/main/frontend/generated/`, which is gitignored.
- `liquibase-ui-dist`: no jpackage and no OS profiles. It assembles `target/dist/` with the app
  JAR, `LICENSE`, `NOTICE` and `README-run.md` (java -jar, bind/proxy notes, data dir, workspace
  root, drivers dir). `NOTICE` moves from `src/main/jpackage/common/` to `src/main/dist/`, drops
  OpenJFX and adds Vaadin (Apache-2.0).
- **No JDBC drivers are bundled.** Task 30 inspects the JAR for driver classes (AC24).

---

## 14. Errors

New `ErrorCode` values, all added in **Task 7** so `ErrorCode.java` changes only once:

| Code                       | Raised by                                              |
|----------------------------|--------------------------------------------------------|
| `SETUP_ALREADY_COMPLETED`  | `UserAccountService.createFirstAdmin`                  |
| `USERNAME_TAKEN`           | `createUser`                                           |
| `USERNAME_INVALID`         | `createUser`, `createFirstAdmin`                       |
| `PASSWORD_POLICY_VIOLATION`| `createUser`, `createFirstAdmin`, `resetPassword`      |
| `USER_NOT_FOUND`           | admin actions                                          |
| `LAST_ADMIN_REQUIRED`      | disable/demote of the last enabled ADMIN               |
| `ACCOUNT_LOCKED`           | `loginDecision` (logged only; UI shows generic error)  |
| `ACCESS_DENIED`            | role check inside an action                            |
| `VAULT_LOCKED`             | engine runtime (§6.2)                                  |
| `VAULT_PASSWORD_INVALID`   | `EncryptedSecretStore.unlock` (§6.2)                   |
| `PATH_OUTSIDE_ROOT`        | workspace/project containment (§10)                    |

Every code has an `error.<CODE>` i18n key. Views never show stack traces or raw exception messages
from the engine, only the mapped key plus a redacted detail where one exists.

---

## 15. Decisions on PLAN open questions

| # | Question                    | Decision                                                                                     |
|---|-----------------------------|----------------------------------------------------------------------------------------------|
| 1 | Versions / toolchain pin    | Latest Boot 4.1.x patch (pinned in Task 3); enforcer `[25,26)` only, no `.sdkmanrc`           |
| 2 | Bind default                | `127.0.0.1:8080`; remote via TLS reverse proxy                                               |
| 3 | Health endpoint             | Actuator with `/actuator/health` only, anonymous, `show-details: never`, everything else off  |
| 4 | Login lockout               | Incremental delay + lock after 10 failures; ADMIN unlock; last ADMIN gets a 15 m timed lock   |
| 5 | Vault auto-unlock           | No. Manual ADMIN unlock only                                                                 |
| 6 | Driver JAR upload           | No upload; operator-managed `drivers/` and `extensions/`                                     |
| 7 | `.cursor/` mirror           | Task 2 scope: AGENTS/CLAUDE/.claude/CURSOR.md only (as listed in PLAN)                       |
| 8 | Logical DB selector         | Derived from the open project's `LogicalDatabase`s                                           |

Plan deltas these decisions cause (implementation follows TECH):

- **Task 5 / Task 9:** add `spring-boot-starter-actuator` to `liquibase-ui-app/pom.xml` and permit
  `/actuator/health` in `SecurityConfiguration`. This dependency is not in PLAN's table.
- **Task 7:** `UserAccount` lockout fields (§5.2) and all `ErrorCode`s in §14.
- **Task 18:** `EncryptedSecretStore` wrong-password check (§6.2).
- **Task 5 / Task 30 / AC2 (decided 2026-12-09):** every `package` is a production build (§13);
  there is no `-Pproduction` profile. The stylesheet is a static resource under
  `META-INF/resources/styles/`, and `.gitignore` excludes `src/main/frontend/generated/`.
- **Task 9 (2026-12-09):** `LiquibaseUiApplication` carries `@EnableVaadin("io.github.liquibaseui.app")`.
  Without it Vaadin registers routes only from the Boot auto-configuration package
  (`app.bootstrap`), so views under `app.view.*` would not be routes in the running server.
- **Task 11 (decided 2026-12-09):**
  - `ResolvedConnection` (§9.1) also carries the logical database's `ChangelogRoots`;
    `OpenProjectRegistry` fills it, and `OpenDatabase` exposes it.
  - `OperationPlan` carries an optional `RollbackTarget` (tag, count or date; moved from
    `RollbackService` to `core.domain.operation`). `OperationPlanner.planRollback` sets it and the
    plan fingerprint covers it, so execution rolls back exactly the previewed target.
  - Changelog file names are passed to Liquibase relative to the project root, as with the
    Liquibase CLI run from that root.
  - Liquibase runtime (§9.2): only `Driver.connect` runs with the isolated loader as context class
    loader. Opening the `Database`, the work and closing run in a Liquibase scope pinned to
    Liquibase's own class loader, because Liquibase caches its factories process-wide. Liquibase's
    per-database lock and history caches are reset when no operation is in flight.
  - `RELEASE_LOCK` is not an update; it is executed by the lock adapter (Task 12).
- **Task 12 (decided 2026-12-09):**
  - `DatabaseStateReader.status()` lists applied changesets (`DEPLOYED` with the database
    checksum, `FAILED` for exec type FAILED) followed by changelog changesets not yet applied
    (`PENDING` with the changelog checksum). `ChangesetStatus.deployed()` is the only test for
    "deployed": `OverviewService` and `PromotionGateService` ignore `PENDING` entries, so a changeset
    pending on the predecessor never counts as promoted.
  - `ChangelogInspector`/`ChangelogService` take the project root plus the project-relative
    changelog path; keys are project-root-relative (`ChangelogPaths`), the same as the tracking table.
  - `LiquibaseLockAdapter` inspects and releases both `DATABASECHANGELOGLOCK` and
    `DATABASECHANGELOGLOCK_DML` without resolving a changelog; `RELEASE_LOCK` plans from
    `ExecutionService` are executed through it.
- **Task 13 (decided 2026-12-09):**
  - Each registry destination has a stub `@Route` view in `view/<screen>/` (extends
    `layout/PendingScreen`, "not built yet"). Each screen task replaces its stub. The First launch
    stub at `""` replaces the Task 2 `PlaceholderView`.
  - `NavDestination` also carries `subtitleKey` (`nav.<id>.subtitle`) for the page header; labels
    are `nav.<id>`.
  - Minimal `session/ProjectSession` (project, root, selected logical database) and
    `ui/BackgroundTasks` (executor → `UI.access`, `error.<CODE>` notification) land here because
    `MainLayout` needs them; Task 14 completes both.
  - `MainLayout` carries `@PermitAll`: Vaadin's access control also checks parent layouts.
  - The worker executor reads the current `SecurityContextHolder` strategy per task, because Vaadin
    installs its own strategy during startup, possibly after the executor bean exists.
- **Task 17 (decided 2026-12-09):**
  - `JdbcConnectionTester` opens the connection's SSH tunnel (`SshTunnelGateway`) when it has a
    profile and connects through `127.0.0.1:<local port>`, as the runtime does (§9.2); a URL
    override combined with a tunnel is `VALIDATION_FAILED`. `CoreServiceConfiguration` passes the
    `JschSshTunnelGateway`. Views keep calling `ConnectionService.testConnection` only.
  - Logical databases (name + changelog root inside the project) are added and renamed by ADMINs
    on the Connections screen. An initialized project has none, and every connection needs one.
  - MongoDB connections are editable (connection string, database, extension JAR and dependency
    JARs from the scanned folders), but Test connection reports that MongoDB testing is not
    supported yet: no `ConnectionTester` handles MongoDB.
- **Task 19 (decided 2026-12-10):**
  - `ui/StatusChip` lands with the Overview (its first user). It is an Aura `Badge` with one theme
    variant and icon per `ChangesetState`, plus `UNAVAILABLE`; no stylesheet change.
  - "Blocked by gate" cells come from `PromotionGateService.evaluate` per environment against its
    predecessor, using the statuses the Overview already read (no extra database access).
- **Task 22 (decided 2026-12-11):**
  - `OperationPlanner.planPromotion(connectionId, eligibleCount, overrideReason)` builds the
    `DDL_PROMOTION` plan: the engine previews `update-count-sql` for exactly the gate's eligible
    count, and the fingerprint covers that SQL. The app never assembles plans itself.
  - `PreviewExecutePanel.setOnPreviewed` hands the previewed plan to the host. Promote evaluates
    `ApprovalPolicy` on it, shows "Awaiting approval" and keeps Promote disabled while approval is
    withheld (`ExecutionService` still enforces it).
  - Promote applies the gate's eligible pending changesets: a gap or checksum drift blocks only what
    follows it, so the contiguous prefix before it stays promotable (v2 TECH §3.3, unchanged in v7).
    "A blocked gate disables Promote" (AC14) applies when nothing is promotable. The override (a
    20–1000 character reason, entered in a dialog) is offered only for a gap or checksum drift
    against the predecessor, never for target drift or an unreadable predecessor (v2 TECH §3.4).
- **Task 23 (decided 2026-12-11):**
  - Liquibase OSS cannot run hand-picked changesets (`update-one-changeset` is Pro-only), and a
    plain `update` would also run unselected data fixes. A Data fixes selection is therefore always
    the **next N pending** DML changesets in changelog order: ticking a fix also selects the pending
    fixes before it, unticking one deselects the fixes after it. What is shown selected is what runs.
  - `OperationPlanner.planDmlUpdate(connectionId, count)` builds that plan; the engine previews
    `update-count-sql` and executes `update-count` for the count on the DML tracking tables. A
    `DML_UPDATE` with count 0 keeps running every pending fix (`update`), as the standalone
    Preview & Execute route does.
  - `StatusService.status(connectionId, trackingTableName)` reads `DATABASECHANGELOG_DML`, so the
    list shows which fixes already ran on the target. Any recorded execution (including `FAILED`)
    counts as run, as for Liquibase.
- **Task 24 (decided 2026-12-11):**
  - `RollbackService.scope(connectionId, target)` returns the rollback candidates (newest first,
    with defined/supported flags) from the same reader `planBy*` uses, so the Rollback screen shows
    the scope before preview. `planBy*` still refuses a scope with any undefined or unsupported
    rollback.
  - The screen lists every applied DDL changeset (`StatusService.status`, newest first) as In scope,
    Blocked or Untouched. A blocked row disables Preview and Execute and shows the reason.
  - The date method is entered and read as UTC (labelled so), the zone of `RollbackTarget.dateUtc`.
- **Task 25 (2026-12-11):**
  - The Locks screen inspects each connection of the selected logical database with
    `LockService.inspect` (DDL lock, else DML lock). A connection that cannot be inspected shows as
    Unavailable with its `error.<CODE>` text; the others still load. No polling: open and Refresh.
  - Release does not call `LockService.release` (no audit, no operation lock). It runs
    `OperationPlanner.planReleaseLock` through `ExecutionService`, which takes
    `ConnectionOperationLock`, audits `LOCK_RELEASED` as the logged-in user, and reaches the lock
    adapter's Liquibase release-locks command via `LiquibaseUpdateExecutor` (Task 11/12).
  - A confirm dialog precedes every release; on a protected environment it needs the exact typed
    connection name, re-checked on click.
- **Task 26 (decided 2026-12-11):**
  - The audit store is H2 over JDBC and `AuditRepository` has no offset paging, so the Audit log
    does not use a lazy `DataProvider` (its fetches run on the request thread). It loads a capped
    window off-thread through `BackgroundTasks`: `AuditService.findByConnection` for every
    connection of the selected logical database, merged newest first and capped at the latest 500
    events. The grid holds those rows in memory, and the summary says when older events are not
    shown. Refresh reloads; there is no polling. Both downloads export exactly the loaded rows.
  - Execution events carry only the connection id, so the project, environment and connection
    names are filled from the open project when the stored event has none.
  - Every text field is redacted (`RedactionSanitizer`) when the row is built, so the grid, the
    detail panel, CSV and JSON show the same redacted values.
  - An `OPERATION_STARTED` event has the outcome `STARTED` (neutral chip, also in both exports),
    no longer the desktop app's `PREVIEW`: execute writes it before every run, and nothing was
    previewed.
- **Task 27 (decided 2026-12-11):**
  - `SchemaToolsPort` and `DriftDetectionPort` requests name connections by `ConnectionId`; the
    URL/username/password `JdbcConnection` record is removed. `LiquibaseSchemaToolsAdapter` opens
    each side through `LiquibaseConnectionRuntime.withDatabase` (vault, isolated `Driver.connect()`,
    SSH tunnel, typed and redacted failures; §9.2) and hands the open `Database`s to Liquibase's
    `diff` / `generate-changelog` commands, so Liquibase never opens a URL. Diff opens the target
    inside the reference's operation.
  - Diff compares tables, views, columns, indexes, foreign/primary keys, unique constraints and
    sequences. The catalog is left out: environments usually have different database names, which
    Liquibase would otherwise always report as a difference (and drift detection as drift).
  - Planning moves into `SchemaToolsService`: `planGenerateChangelog` returns the project-relative
    file and whether it exists, without touching a database. The output must end in `.xml`,
    `.yaml`, `.yml` or `.json`, and stay inside the project root lexically and by real path (the
    file or its nearest existing parent; a dangling symlink is refused), else `PATH_OUTSIDE_ROOT`.
    `generateChangelog(request, overwriteConfirmed)` re-checks the path and replaces an existing
    file only when confirmed (`VALIDATION_FAILED` otherwise).
  - The screen offers the project's JDBC connections (`EngineCapabilities.supportsJdbc`); diff of a
    connection with itself is refused. Neither tool is audited: both only read the databases.
- **Task 29 (decided 2026-12-11):**
  - Drift detection works on the selected logical database. The user picks the environment to
    check and a baseline environment; each stands for its JDBC connection of that logical
    database (one item per connection, by rank then name). The baseline defaults to the nearest
    lower-ranked environment (the promotion predecessor) and can be changed; comparing an
    environment with itself is refused. The baseline is the expected side, the checked
    environment the actual side, so "Missing" means in the baseline but not in the checked
    environment. The check runs only when started (no polling) and is not audited.
  - `LiquibaseDriftDetectionAdapter` parses Liquibase's real `DiffToReport` layout: `NONE`
    sections are skipped, objects listed under their section header become one item each, and a
    changed object's `… changed from … to …` lines become its detail. Items are typed
    `<KIND>_<TYPE>` (e.g. `MISSING_TABLE`); the screen translates kind and known types, and shows
    anything else raw.
- **Task 31 (decided 2026-12-12):**
  - `AppLayeringArchitectureTest` (ArchUnit, plain JUnit with `ClassFileImporter`; the app takes
    the core `archunit` library as a test dependency, not `archunit-junit5`, so no extra test
    engine runs on the JUnit 6 platform):
    - `app.view`, `layout`, `ui`, `presentation` and `navigation` must not depend on `liquibase..`,
      `java.sql..`, `javax.sql..`, `org.h2..`, the engine or the store.
    - Elsewhere in the app only `app.config` and `@Configuration` classes may; the one allowlisted
      exception is `service/ChangesetAuthoringService` (it validates authored changesets with the
      engine's `LiquibaseChangelogInspector`), kept as known debt.
    - AC18 rule: in Vaadin `Component` classes under `app.view`, every call to (or method
      reference of) the ten engine-backed services of §8 sits in a lambda body, or in a private
      method whose every caller is a lambda body. Helpers that are not components (`*Loader`,
      `PreviewPlans`) are allowed. The rule cannot prove the lambda is handed to
      `BackgroundTasks`; it rules out calls from constructors, `onAttach` and listener methods.
    - No class in any module is (meta-)annotated with Spring MVC `@Controller`/`@RestController`.
  - Engine and store get their own `*ArchitectureBoundaryTest` (source import scan, like core and
    cli): no `javafx.`, `com.vaadin.`, `org.springframework.security.`, app module or controller
    annotations.

---

## 16. Testing strategy

| Layer  | Tooling                                                     | Examples                                                       |
|--------|-------------------------------------------------------------|----------------------------------------------------------------|
| core   | JUnit 6 + AssertJ, in-memory fakes                          | `UserAccountServiceTest` (first admin, policy, lockout, last admin) |
| store  | JUnit + `@TempDir`                                          | `H2UserAccountRepositoryTest` (raw row is a hash, unique username) |
| engine | JUnit + Testcontainers (Docker) PostgreSQL                  | runtime open/close with temp drivers dir, update, status, locks |
| app    | `browserless-test-junit6` with Spring; `spring-security-test` | `LoginViewTest`, `MainLayoutTest`, one test per view; `SecurityConfigurationTest` |
| arch   | ArchUnit                                                    | single `AppLayout`, no engine/store/JDBC/Liquibase in views, no `@RestController`, core/engine/store/cli forbid `com.vaadin..`, `org.springframework.security..`, `javafx..` |

The existing JaCoCo setup is kept. Engine Testcontainers tests need Docker; if Docker is missing
they are skipped, not failed, as today. No browser-driven (TestBench/Selenium) tests in v7.

---

## 17. Hard safety rules (unchanged, restated)

No `drop-all`. No direct writes to Liquibase tracking tables. No secrets in `liquibase-ui.yaml` or
logs. Mandatory preview before execute. Liquibase remains the executor. Isolated drivers use
`Driver.connect()`, never `DriverManager`. Mutating operations take `ConnectionOperationLock`
(singleton `InMemoryConnectionOperationLock`; single node only).
