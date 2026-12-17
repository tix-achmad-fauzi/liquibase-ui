# AGENTS.md

Canonical instructions for AI coding agents working in this repository.

Tool-specific companions:

- Cursor: [CURSOR.md](./CURSOR.md)
- Claude Code: [CLAUDE.md](./CLAUDE.md)

When those files and this file disagree, **this file wins** for architecture, safety, and code
conventions. Tool files win only for skill/command/rule loading mechanics.

---

## 1. What this product is

**liquibase-ui** is a **web GUI for Liquibase Open Source, run as a shared multi-user server**.
Users log in through a browser, open Git-backed changelog projects from the server's workspace
root, connect to databases with **operator-supplied JDBC drivers**, preview SQL, and execute
migrations with safety gates.

The UI is a **Vaadin Flow** application inside a Spring Boot servlet process (since v7, see
[ADR-028](./docs/adr/ADR-028.md)). It is **not** a REST API, a public website or a SaaS backend.
The only HTTP surface is the Vaadin app plus `/actuator/health`.

| Field            | Value                                                                                              |
|------------------|----------------------------------------------------------------------------------------------------|
| Group / artifact | `io.github.liquibaseui` / `liquibase-ui`                                                           |
| Version          | `0.1.0-SNAPSHOT`                                                                                   |
| License (spec)   | Apache License 2.0                                                                                 |
| Runtime          | Java 25 LTS (enforced `[25,26)`)                                                                   |
| UI               | Vaadin Flow 25.3.7, Aura theme (light + dark)                                                      |
| DI / web runtime | Spring Boot 4.1.x servlet app, embedded Tomcat; Spring Security form login                         |
| Default bind     | `127.0.0.1:8080` (`server.address` / `server.port`); remote use behind a TLS reverse proxy         |
| Users / roles    | Local users in H2 (Argon2id); roles `ADMIN`, `OPERATOR` ([ADR-029](./docs/adr/ADR-029.md))         |
| Migrations       | Liquibase OSS 4.x (pinned in parent POM; currently 4.32.0)                                         |
| Build            | Maven multi-module + Maven Wrapper (`./mvnw`); every `package` is a Vaadin production build (no Node) |
| Server data      | `liquibase-ui.data-dir`, default `~/.liquibase-ui/` (drivers, extensions, vault, audit H2, users H2, logs) |
| Workspace root   | `liquibase-ui.workspace-root`; projects can only be opened inside it                              |
| Project file     | `<project-root>/liquibase-ui.yaml` (secret-free, Git-committed)                                    |
| Distribution     | Executable Spring Boot JAR (no native installers)                                                  |

**Transition note (v7):** until v7 PLAN Task 4 lands, `liquibase-ui-app` still contains the legacy
JavaFX shell. Do not extend it; it is being removed. Legacy code stays readable through
`git show 25bd274:<path>`.

### Design priorities (when requirements conflict)

1. Prevent unintended or unqualified database changes.
2. Preserve Liquibase as the authority for execution and deployment state.
3. Keep secrets out of projects, logs, previews, audit exports, and the browser.
4. Keep the Vaadin UI responsive: no blocking work on request/UI threads.
5. Produce actionable, typed errors instead of raw implementation exceptions.
6. Keep `core` reusable for the headless CLI (`liquibase-ui-cli`).

---

## 2. Current implementation status

Specs are versioned under `docs/vN/`. Do **not** treat root `docs/PRD.md` or `docs/TECH.md` as
feature specs — they are indexes only.

| Directory  | Milestone                                                     | Status for agents                   |
|------------|---------------------------------------------------------------|-------------------------------------|
| `docs/v1/` | M0 + M1 — single environment, relational engines              | Implemented (foundation)            |
| `docs/v2/` | M2 — promotion gate, DML, matrix, audit UI                    | Implemented                         |
| `docs/v3/` | M3 — mockup UI (screens 1–9), MongoDB, rollback, locks        | Implemented (JavaFX; UI superseded) |
| `docs/v4/` | M4 — first launch, packaging, public v1                       | Implemented; jpackage withdrawn     |
| `docs/v5/` | Post-v1 P1                                                    | Implemented                         |
| `docs/v6/` | P2 architecture constraints                                   | Implemented (guardrails, seams)     |
| `docs/v7/` | JavaFX → Vaadin 25 shared server, auth, RBAC, live data       | **Active implementation**           |

**Before writing code:** confirm the spec directory (default `docs/v7`) with the user or the
command arguments. Read that directory’s `PRD.md`, `TECH.md`, and `PLAN.md`.

If PRD and TECH disagree, **TECH is the implementation authority**. Flag the mismatch to the user;
do not silently pick PRD.

Changing an accepted TECH default requires an ADR under `docs/adr/` **before** implementation.

---

## 3. Repository layout

```text
liquibase-ui/
├── pom.xml                          # parent BOM, Java 25, pinned versions (Spring Boot, Vaadin)
├── mvnw / mvnw.cmd
├── liquibase-ui-core/               # domain, ports, use-case services (no adapters)
├── liquibase-ui-engine/             # Liquibase + JDBC adapters + isolated classloaders + runtime
├── liquibase-ui-store/              # YAML descriptor, vault, H2 audit, H2 users, preferences
├── liquibase-ui-cli/                # headless CLI over core/engine/store (no app, no Vaadin)
├── liquibase-ui-app/                # Vaadin views, layout, security, Spring wiring, i18n, styles
├── liquibase-ui-dist/               # assembles the executable JAR + LICENSE/NOTICE/run README
├── docs/                            # versioned PRD / TECH / PLAN + ADRs + mockups
├── AGENTS.md / CURSOR.md / CLAUDE.md
├── .cursor/                         # Cursor skills, commands, rules
└── .claude/                         # Claude Code skills, commands, CLAUDE.md
```

Base package: `io.github.liquibaseui.{core,engine,store,cli,app}`.

### Module responsibilities

| Module     | Owns                                                                                                  | Must not own                                                              |
|------------|-------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------|
| **core**   | Domain records (incl. users/roles), ports, use-case services, `ErrorCode` / `CoreException`, redaction | Vaadin, Spring, Spring Security, JavaFX, Liquibase types, H2, YAML I/O    |
| **engine** | Liquibase facade and runtime, JDBC adapters, artifact classloaders, preview/update/status/locks       | UI, project YAML schema, vault crypto, Spring Security                    |
| **store**  | `liquibase-ui.yaml` I/O, encrypted vault, H2 audit, H2 users, password hashing, recent projects       | Liquibase API, Vaadin, Spring Security                                    |
| **cli**    | Headless commands reusing core services                                                               | Vaadin, Spring Security, `app` classes                                    |
| **app**    | Vaadin views/layout/components, Spring Security config, Spring wiring of core/engine/store, session state, i18n, styles | Business rules, Liquibase calls, JDBC, SQL to tracking tables, REST/MVC controllers |
| **dist**   | Executable JAR assembly, LICENSE/NOTICE, run README                                                   | Feature code, native installers                                           |

### Dependency direction (enforced by design)

```text
app ──► core
 │        ▲
 ├──────► engine ──► core   (engine implements core ports)
 └──────► store  ──► core   (store implements core ports)
cli ──► core, engine, store
```

`core` **MUST NOT** depend on `engine`, `store`, `app`, Vaadin, Spring, Spring Security, JavaFX,
Liquibase, or H2. `engine`, `store` and `cli` **MUST NOT** depend on Vaadin or Spring Security.

Liquibase types **must not leave** `engine`. Vaadin views **must not** contain Liquibase, JDBC,
persistence or business logic; they call core services. Only `app.config` may reference engine and
store adapter classes (to wire them).

---

## 4. Hard safety rules

These are product invariants, not style nits. Violating them is a defect.

1. **No `drop-all`.** Do not implement Liquibase `dropAll` or any equivalent wipe.
2. **No direct writes to Liquibase tracking tables** (`DATABASECHANGELOG`, `DATABASECHANGELOGLOCK`,
   or DML equivalents). Read through `DatabaseStateReader`; mutate only through `MigrationEngine`.
   Release locks only through Liquibase APIs.
3. **No secrets in committed config.** `liquibase-ui.yaml` is secret-free. Credentials live in the
   vault (`credentialRef` only). Reject secret-like YAML keys.
4. **Redact secrets** from logs, previews, exceptions, audit payloads, and copied SQL when they
   would leak passwords or URL user-info. Use `RedactionSanitizer`.
5. **Preview before mutation.** DDL (and DML) execute only after a confirmed preview of a current,
   fingerprinted plan.
6. **Liquibase is the execution authority.** Do not invent a parallel migrator or parse CLI stdout
   as the source of truth.
7. **HTTP surface is the Vaadin app only.** The servlet runtime exists solely to serve the Vaadin
   UI (ADR-028). Do not add `@RestController`, `@Controller`, Spring MVC handlers, OpenAPI, or other
   endpoints. Actuator is allowed for **`/actuator/health` only** (anonymous, no details); every
   other Actuator endpoint stays disabled.
8. **No bundled JDBC drivers** in the distribution. Operators drop JARs into
   `<data-dir>/drivers/` and `<data-dir>/extensions/`. **No in-app JAR upload** (it would be code
   execution on the server).
9. **Isolated drivers use `Driver.connect()`**, not `DriverManager`. Classloader isolation is **not
   a sandbox** — the UI must keep that warning.
10. **Mutating use cases are serialized per connection** via `ConnectionOperationLock` (singleton
    `InMemoryConnectionOperationLock`; single server node).
11. **Vaadin threading:** JDBC, Liquibase, Git and other slow I/O never run on a Vaadin
    request/UI thread. Run them on the injected bounded executor (via `BackgroundTasks`) and touch
    components only inside `UI.access(...)` with `@Push`.
12. **Path containment:** changelog and include paths must not escape the project root; projects
    must not escape the workspace root; every UI-supplied path is checked with `toRealPath()`
    containment (symlinks included).
13. **Safe YAML loading** (no arbitrary object deserialization).
14. **Scope of multi-user features:** authentication and the two roles `ADMIN` / `OPERATOR` are as
    specified in ADR-029. Do not add more roles, per-project permissions, SSO/OIDC/LDAP, clustering,
    vault auto-unlock (env var / file), or OS keychain adapters unless the active spec requires
    them.
15. **Secrets never reach the browser.** Passwords flow client → server only; never bind a secret
    to a read-back field, preview, export, notification or log line. The vault is unlocked only by
    an ADMIN in the UI.
16. **Authorization is server-side.** Protect views with `@RolesAllowed` / `@PermitAll` and re-check
    the role inside ADMIN-only actions; hiding a button is not a security control.
17. **Passwords are stored only as Argon2id hashes** and are never logged.

---

## 5. Architecture patterns

### Ports (core) — implement in engine, store or app

Typical ports: `ProjectRepository`, `SecretStore`, `AuditRepository`, `ArtifactRegistry`,
`ChangelogInspector`, `DatabaseStateReader`, `MigrationEngine`, `ConnectionTester`, `ClockPort`,
`OsUserProvider` (acting user), `ConnectionOperationLock`, and from v7 `UserAccountRepository`,
`PasswordHasher`, `ConnectionDescriptorLookup`.

### Use-case services (core)

Keep orchestration here: `ProjectService`, `ConnectionService`, `ChangelogService`, `StatusService`,
`OperationPlanner`, `ExecutionService`, `EnvironmentService`, `PromotionGateService`,
`OverviewService`, `AuditService`, `RollbackService`, `LockService`, `SchemaToolsService`,
`DriftDetectionService`, and from v7 `UserAccountService`.

### Domain style

- Prefer **Java records** with compact constructors.
- Validate with `Objects.requireNonNull` and `IllegalArgumentException` / `CoreException`.
- Copy collections with `List.copyOf` so aggregates stay immutable.
- Identifiers are typed (`ProjectId`, `ConnectionId`, `UserId`, …), usually UUID wrappers.
- Typed failures: throw `CoreException` with an `ErrorCode`. Do not leak JDBC/Liquibase exceptions
  to the UI.

### Engine

- Relational adapters per engine (PostgreSQL, MySQL, MariaDB, …) plus MongoDB; capabilities via
  `EngineCapabilities`, never `if (engine == …)`.
- Open connections for the operation duration only; **no connection pools**.
- `LiquibaseConnectionRuntime` resolves `ConnectionId` → vault credential → isolated driver →
  optional SSH tunnel → Liquibase `Database`.
- Set thread context classloader only inside bounded engine calls; restore afterward.
- Preview via Liquibase `update-sql` (and scoped variants); execute via Liquibase `update` /
  `update-count` / rollback commands as specified in the active TECH.

### Store

- Descriptor: atomic write (temp file + replace); `.bak` for recovery only.
- Vault: Argon2id KDF + AES-256-GCM (`EncryptedSecretStore`), one per server. No password recovery.
- Audit: embedded H2 at `<data-dir>/audit.mv.db`, append-only, **no Spring Data JPA**.
- Users: embedded H2 at `<data-dir>/users.mv.db`, plain JDBC, **no Spring Data JPA**.
- POSIX owner-only permissions on vault/audit/users files where supported.
- Stores take explicit `Path`s from the app; do not rely on `user.home` defaults in server code.

### App (Vaadin)

- `LiquibaseUiApplication` (`@SpringBootApplication`, servlet) + `AppShell`
  (`AppShellConfigurator`, `@Push`, Aura). Configuration in `LiquibaseUiProperties`
  (`liquibase-ui.*`).
- Core services are plain classes wired as beans in `app.config` (no Spring annotations in core).
- One `MainLayout` (`AppLayout`) is the only shell. Destinations come from `NavigationRegistry`
  (group, placement, labelKey, viewClass, requiredRole, projectScoped, mockupRef); keep the four
  sidebar groups Workspace / Operations / Environment / Setup.
- Views are Spring-managed `@Route` components using constructor injection. Keep them small and
  extract reusable components into `app.ui`; put FX-free/Vaadin-free mapping logic in
  `app.presentation`.
- Per-user state lives in `@VaadinSessionScope` beans (`ProjectSession`); server-wide state in
  singletons (vault, `OpenProjectRegistry`, operation lock).
- User-visible strings go in `liquibase-ui-app/src/main/resources/i18n/messages_en.properties` and
  are read through `MessagesI18nProvider` / `getTranslation`. No hardcoded English in Java.
- Colors come from the Aura/`--lbui-*` token stylesheet `src/main/resources/META-INF/resources/styles/liquibase-ui.css`; no
  inline colors in Java.
- Startup must not wait for driver scanning.

Visual contract: `docs/mockups/` (may be gitignored locally) and `docs/v3`+, rendered with Aura.

---

## 6. Java and project conventions

### Language and style

- Java **25**, `maven.compiler.release=25`, UTF-8.
- **2-space indent**, no tabs.
- **No Lombok.** Write constructors, accessors, and `equals`/`hashCode` explicitly (records cover
  most domain types).
- Constructor injection only. No field `@Autowired`.
- Prefer `final` fields. Keep classes focused; avoid speculative frameworks and factories (YAGNI).
- Public APIs: fail fast on null with named messages (`"plan is required"`).
- Do not return `null` for collections; use empty lists. Use `Optional` only for true absence of a
  single value.
- Catch specific exceptions; never swallow; always pass `cause` when wrapping.
- Use try-with-resources for JDBC, streams, and classloaders that are `AutoCloseable`.

### Naming

| Kind              | Pattern                                    | Example                                                 |
|-------------------|--------------------------------------------|---------------------------------------------------------|
| Test methods      | `method_whenCondition_expectedOutcome`     | `execute_whenPreviewNotConfirmed_throwsValidationError` |
| Ports             | interface in `core.port`                   | `MigrationEngine`                                       |
| Adapters          | concrete in engine/store                   | `UpdateSqlMigrationEngine`, `H2AuditRepository`         |
| Vaadin views      | `*View` in `app.view.<screen>`             | `app.view.promote.PromoteDdlView`                       |
| Routes            | kebab-case `@Route` value                  | `@Route(value = "data-fixes", layout = MainLayout.class)` |
| Reusable UI       | noun in `app.ui`                           | `StatusChip`, `PreviewExecutePanel`                     |
| i18n keys         | dotted, screen-scoped                      | `view.promote.title`, `error.VAULT_LOCKED`              |

### Logging

SLF4J. Log to the console and `<data-dir>/logs/liquibase-ui.log` (rolling) with the masking
pattern in `logback-spring.xml`. Do not log SQL by default. Usernames may be logged; passwords,
hashes and vault contents never. Do not add telemetry unless a later spec requires it.

### Dependencies

Pin versions in the parent POM (Spring Boot and Vaadin via BOM imports). Do not use Maven version
ranges for Liquibase or drivers. New runtime dependencies need a TECH-level reason; prefer
test-scope Testcontainers over shipping extra engines.

Spring is used for DI, the Vaadin servlet integration, Spring Security form login and the health
endpoint. Do **not** apply REST, Spring Data JPA, OpenAPI or OAuth2 patterns from generic Spring
skills.

---

## 7. Testing

### Stack

- JUnit (JUnit 6 line managed by Spring Boot from v7 Task 3; JUnit 5 before), AssertJ, Mockito.
- ArchUnit for module-boundary and layering tests — add tests when touching dependency rules.
- Testcontainers (PostgreSQL / MySQL family) for engine contract tests; Docker must be available for
  those tests.
- Vaadin UI: **browserless** UI unit tests (`com.vaadin:browserless-test-junit6`), with Spring
  where needed. No TestBench/Selenium browser tests.
- Security: `spring-security-test`.

### Where tests live

Mirror main packages under each module’s `src/test/java`.

Core tests should not boot Spring or Vaadin. Engine tests may use Testcontainers. Store tests may
use temp directories and H2. App tests use browserless UI tests and `@SpringBootTest` with a temp
data dir.

### Expectations

- Cover domain invariants, error codes, expiration/fingerprint, gate decisions, and redaction.
- Cover role restrictions (OPERATOR denied ADMIN views/actions) for every protected view.
- New production logic needs tests in the same change.
- Prefer fakes/in-memory port implementations in core tests over Mockito when a small fake is
  clearer.
- Do not hit real customer databases in tests.
- `/create-unit-test` and `/fix-unit-test` aim for strong JaCoCo branch coverage on the target
  class; load the jacoco skill when working those commands.

### Commands

Always use the wrapper from the repository root:

```text
./mvnw -DskipTests validate
./mvnw test
./mvnw -pl liquibase-ui-core test
./mvnw -pl liquibase-ui-engine test
./mvnw -pl liquibase-ui-app -am test
./mvnw clean package
```

Do not add a `timeout` parameter to Maven. If a test run needs Testcontainers, say so and run it; do
not skip integration tests silently unless the user asks.

To run the app and check edits live, use the Vaadin dev loop
(`liquibase-ui-app/.vaadin/vaadin-dev`), described in
[liquibase-ui-app/AGENTS.md](./liquibase-ui-app/AGENTS.md).

---

## 8. Documentation workflow

Each milestone directory contains `PRD.md`, `TECH.md`, and `PLAN.md`. From v3, mockups in
`docs/mockups/` are the visual spec.

Vibe command sequence (pass a spec directory, not the repo root):

```text
/vibe-fetch-context   {PRD} {TECH} {docs/vN}   # optional Confluence import
/vibe-plan            docs/vN
/vibe-build           docs/vN                  # one PLAN.md task, then stop
/vibe-build-all       docs/vN                  # remaining tasks (still task-scoped)
/vibe-validate        docs/vN                  # report only; do not fix until asked
/vibe-review          docs/vN [scope]
/vibe-lessons-learned docs/vN
/generate-test-cases  docs/vN path/to/Class.java
```

`/vibe-build` rules that always apply, even without the command:

- Implement **one** unchecked PLAN.md task unless the user asked for more.
- Only touch files listed for that task.
- After verify succeeds, mark the checkbox `[x]` in `PLAN.md`.
- If PRD/TECH/PLAN contradict the code or each other, **stop and ask**.
- Touch `liquibase-ui-dist` only in a task that lists it.
- Do not edit other versions’ spec directories except for honest cross-links.

Root stubs `docs/PRD.md` and `docs/TECH.md` stay indexes. Feature text goes in `docs/vN/`.

---

## 9. Git and commits

- Do not commit unless the user asks.
- Do not update git config, force-push, skip hooks, or amend unless the user explicitly requests
  it (and amend rules in the user session still apply).
- Prefer conventional commits with the project emoji map used by `/commit`:
    - `✨ feat`, `🐛 fix`, `📝 docs`, `♻️ refactor`, `✅ test`, `🔧 chore`, `👔 feat` (business logic),
      `🗃️ db`, `🧵 feat` (concurrency), `🌐 feat` (i18n)
- Subject: imperative, present tense, ≤ 72 characters.
- Pre-commit default for `/commit` is `mvn clean package`. Use `/commit-no-compile` only when the
  user wants to skip the build.

Do not commit secrets, `vault.enc`, `*.mv.db`, `~/.liquibase-ui/**`, or mockup binaries the user did
not intend to track. `docs/mockups/` is gitignored in this clone.

---

## 10. Skills (load before generating code)

Skills live in `.claude/skills/` and `.cursor/skills/`. The Vaadin skills currently exist **only in
`.claude/skills/`**; Cursor reads them from there until the trees are mirrored.

| When                                                      | Load                                                                                     |
|-----------------------------------------------------------|------------------------------------------------------------------------------------------|
| Any Java change                                           | `code-quality/SKILL.md` if reviewing or refactoring                                      |
| Spring bootstrap / beans / config                         | `spring-boot/SKILL.md` — **ignore REST/JPA/OpenAPI chapters**                            |
| New types, strategies, factories                          | `design-patterns/SKILL.md`                                                               |
| Coverage, JaCoCo, unit-test commands                      | `jacoco/SKILL.md`                                                                        |
| Views, routes, `AppLayout`, navigation                    | `views-and-navigation`, `vaadin-layouts`, `reusable-components`, `responsive-layouts`    |
| Grids and lazy data                                       | `data-providers`                                                                         |
| Forms, validation, `Binder`                               | `forms-and-validation`                                                                   |
| Reactive UI state                                         | `signals`                                                                                |
| Strings / `I18NProvider`                                  | `i18n-localization`                                                                      |
| Theme, Aura tokens, dark mode                             | `theming`, `vaadin-aura-design-system`                                                   |
| Login, roles, `VaadinSecurityConfigurer`                  | `security` (form login only; no OAuth2)                                                  |
| Vaadin UI tests                                           | `ui-unit-testing` (browserless)                                                          |
| Codebase questions / knowledge graph                      | `graphify/SKILL.md` (`/graphify`)                                                        |

**Vaadin:** treat the skill files as guidance and verify concrete APIs against the official Vaadin
25 documentation and Javadoc. Do not invent Vaadin APIs or mix in Hilla/React, Swing or JavaFX
patterns. Ignore template skills that do not apply here (BootUI, Resend, OpenTelemetry, Redis, JPA,
pg_trgm, TestBench, client-side views, third-party web components, ECharts, Pickr).

**JavaFX skills** (`javafx-*`, `index.json`) are kept only for reading legacy code from git history.
Do not load them for new work.

---

## 11. What not to do

- Do not add a REST/HTTP API, a second web UI, Hilla/React views, or Electron.
- Do not put Liquibase, JDBC, or H2 types in `core` or in app views.
- Do not hardcode database passwords or connection strings in tests that could look like real
  secrets; use Testcontainers or clearly fake locals.
- Do not “fix” Liquibase checksums by writing SQL to `DATABASECHANGELOG`.
- Do not reorder environments or bypass promotion gates without going through `EnvironmentService` /
  `PromotionGateService`.
- Do not touch Vaadin components from background threads except inside `UI.access`.
- Do not send secrets, password hashes or vault contents to the browser.
- Do not add Lombok, Kotlin, or a second build system.
- Do not rewrite the module graph to simplify a local task.
- Do not edit markdown the user did not ask for, except `PLAN.md` checkboxes when executing a vibe
  build.

---

## 12. Quick orientation for a new session

1. Read this file.
2. Identify the active spec directory (default `docs/v7`) and skim its `PLAN.md` (unchecked tasks).
3. For UI work, load the matching Vaadin skills from §10.
4. For architecture questions, prefer `docs/vN/TECH.md` and existing ports/services over guessing.
5. If `graphify-out/graph.json` exists and the question is about how the code relates, query the
   graph rather than rebuilding it.

When unsure, ask. Silent workarounds are worse than a short clarifying question.
