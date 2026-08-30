# AGENTS.md

Canonical instructions for AI coding agents working in this repository.

Tool-specific companions:

- Cursor: [CURSOR.md](./CURSOR.md)
- Claude Code: [CLAUDE.md](./CLAUDE.md)

When those files and this file disagree, **this file wins** for architecture, safety, and code
conventions. Tool files win only for skill/command/rule loading mechanics.

---

## 1. What this product is

**liquibase-ui** is a **desktop GUI** for Liquibase Open Source. Users manage Git-backed changelog
projects, connect to databases with **user-supplied JDBC drivers**, preview SQL, and execute
migrations with safety gates.

It is **not** a web application, REST API, or SaaS backend.

| Field            | Value                                                            |
|------------------|------------------------------------------------------------------|
| Group / artifact | `io.github.liquibaseui` / `liquibase-ui`                         |
| Version          | `0.1.0-SNAPSHOT`                                                 |
| License (spec)   | Apache License 2.0                                               |
| Runtime          | Java 25 LTS                                                      |
| UI               | JavaFX 25                                                        |
| DI / config      | Spring Boot 4.x with `WebApplicationType.NONE`                   |
| Migrations       | Liquibase OSS 4.x (pinned in parent POM; currently 4.32.0)       |
| Build            | Maven multi-module + Maven Wrapper (`./mvnw`)                    |
| Local data       | `~/.liquibase-ui/` (drivers, vault, audit H2, logs, preferences) |
| Project file     | `<project-root>/liquibase-ui.yaml` (secret-free, Git-committed)  |

### Design priorities (when requirements conflict)

1. Prevent unintended or unqualified database changes.
2. Preserve Liquibase as the authority for execution and deployment state.
3. Keep secrets out of projects, logs, previews, and audit exports.
4. Keep the JavaFX UI responsive.
5. Produce actionable, typed errors instead of raw implementation exceptions.
6. Keep `core` reusable for a future headless mode.

---

## 2. Current implementation status

Specs are versioned under `docs/vN/`. Do **not** treat root `docs/PRD.md` or `docs/TECH.md` as
feature specs — they are indexes only.

| Directory  | Milestone                                              | Status for agents               |
|------------|--------------------------------------------------------|---------------------------------|
| `docs/v1/` | M0 + M1 — single environment, relational engines       | Foundation; largely implemented |
| `docs/v2/` | M2 — promotion gate, DML, matrix, audit UI             | **Active implementation**       |
| `docs/v3/` | M3 — mockup UI (screens 1–9), MongoDB, rollback, locks | Planned                         |
| `docs/v4/` | M4 — first launch, packaging, public v1                | Planned                         |
| `docs/v5/` | Post-v1 P1                                             | Future                          |
| `docs/v6/` | P2 architecture constraints                            | Future                          |

**Before writing code:** confirm the spec directory (`docs/v2`, `docs/v3`, …) with the user or the
command arguments. Read that directory’s `PRD.md`, `TECH.md`, and `PLAN.md`.

If PRD and TECH disagree, **TECH is the implementation authority**. Flag the mismatch to the user;
do not silently pick PRD.

Changing an accepted TECH default requires an ADR under `docs/adr/` **before** implementation.

---

## 3. Repository layout

```text
liquibase-ui/
├── pom.xml                          # parent BOM, Java 25, pinned versions
├── mvnw / mvnw.cmd
├── liquibase-ui-core/               # domain, ports, use-case services (no adapters)
├── liquibase-ui-engine/             # Liquibase + JDBC adapters + isolated classloaders
├── liquibase-ui-store/              # YAML descriptor, vault, H2 audit, preferences
├── liquibase-ui-app/                # JavaFX shell, FXML, controllers, i18n, CSS
├── liquibase-ui-dist/               # packaging (v4); do not fill in during v1/v2
├── docs/                            # versioned PRD / TECH / PLAN + ADRs + mockups
├── AGENTS.md / CURSOR.md / CLAUDE.md
├── .cursor/                         # Cursor skills, commands, rules
└── .claude/                         # Claude Code skills, commands, CLAUDE.md
```

Base package: `io.github.liquibaseui.{core,engine,store,app}`.

### Module responsibilities

| Module     | Owns                                                                               | Must not own                                                 |
|------------|------------------------------------------------------------------------------------|--------------------------------------------------------------|
| **core**   | Domain records, ports, use-case services, `ErrorCode` / `CoreException`, redaction | JavaFX, Spring, Liquibase types, H2, filesystem YAML details |
| **engine** | Liquibase facade, JDBC adapters, artifact classloaders, preview/update/status      | UI, project YAML schema, vault crypto                        |
| **store**  | `liquibase-ui.yaml` I/O, encrypted vault, H2 audit, recent projects, app paths     | Liquibase API, JavaFX                                        |
| **app**    | JavaFX scenes, FXML, controllers, view-models, i18n, CSS, Spring bootstrap         | Business rules, Liquibase calls, SQL to tracking tables      |
| **dist**   | Native installers / jpackage (v4)                                                  | Feature work before v4                                       |

### Dependency direction (enforced by design)

```text
app ──► core
 │        ▲
 ├──────► engine ──► core   (engine implements core ports)
 └──────► store  ──► core   (store implements core ports)
```

`core` **MUST NOT** depend on `engine`, `store`, `app`, JavaFX, Spring, Liquibase, or H2.

Liquibase types **must not leave** `engine`. Controllers **must not** contain Liquibase or
persistence business logic.

---

## 4. Hard safety rules

These are product invariants, not style nits. Violating them is a defect.

1. **No `drop-all`.** Do not implement Liquibase `dropAll` or any equivalent wipe.
2. **No direct writes to Liquibase tracking tables** (`DATABASECHANGELOG`, `DATABASECHANGELOGLOCK`,
   or DML equivalents). Read through `DatabaseStateReader`; mutate only through `MigrationEngine`.
3. **No secrets in committed config.** `liquibase-ui.yaml` is secret-free. Credentials live in the
   vault (`credentialRef` only). Reject secret-like YAML keys.
4. **Redact secrets** from logs, previews, exceptions, audit payloads, and copied SQL when they
   would leak passwords or URL user-info. Use `RedactionSanitizer`.
5. **Preview before mutation.** DDL (and DML) execute only after a confirmed preview of a current,
   fingerprinted plan.
6. **Liquibase is the execution authority.** Do not invent a parallel migrator or parse CLI stdout
   as the source of truth.
7. **No HTTP server.** Spring Boot must stay `WebApplicationType.NONE`. Do not add Spring Web, MVC
   controllers, Actuator, or an embedded servlet container.
8. **No bundled JDBC drivers** in the app distribution. Users drop JARs into
   `~/.liquibase-ui/drivers/`.
9. **Isolated drivers use `Driver.connect()`**, not `DriverManager`. Classloader isolation is **not
   a sandbox** — the UI must keep that warning.
10. **Mutating use cases are serialized per connection** via `ConnectionOperationLock`.
11. **JavaFX thread:** engine/store I/O on background threads; touch controls only on the FX
    Application Thread.
12. **Path containment:** changelog and include paths must not escape the project root.
13. **Safe YAML loading** (no arbitrary object deserialization).
14. **Do not implement web/server mode, multi-user RBAC, or OS keychain adapters** unless the active
    spec version explicitly requires them.

---

## 5. Architecture patterns

### Ports (core) — implement in engine or store

Typical ports: `ProjectRepository`, `SecretStore`, `AuditRepository`, `ArtifactRegistry`,
`ChangelogInspector`, `DatabaseStateReader`, `MigrationEngine`, `ConnectionTester`, `ClockPort`,
`OsUserProvider`, `ConnectionOperationLock`.

### Use-case services (core)

Keep orchestration here: `ProjectService`, `ConnectionService`, `ChangelogService`, `StatusService`,
`OperationPlanner`, `ExecutionService`, plus v2 services (`EnvironmentService`,
`PromotionGateService`, `OverviewService`, `AuditService`).

### Domain style

- Prefer **Java records** with compact constructors.
- Validate with `Objects.requireNonNull` and `IllegalArgumentException` / `CoreException`.
- Copy collections with `List.copyOf` so aggregates stay immutable.
- Identifiers are typed (`ProjectId`, `ConnectionId`, …), usually UUID wrappers.
- Typed failures: throw `CoreException` with an `ErrorCode`. Do not leak JDBC/Liquibase exceptions
  to the UI.

### Engine

- Relational adapters: PostgreSQL, MySQL, MariaDB (distinct registrations).
- Open connections for the operation duration only; **no connection pools in v1/v2**.
- Set thread context classloader only inside bounded engine calls; restore afterward.
- Preview via Liquibase `update-sql` (and scoped variants in v2); execute via Liquibase `update` /
  `update-count` as specified in the active TECH.

### Store

- Descriptor: atomic write (temp file + replace); `.bak` for recovery only.
- Vault: Argon2id KDF + AES-256-GCM (`EncryptedSecretStore`). No password recovery.
- Audit: embedded H2 at `~/.liquibase-ui/audit.mv.db`, append-only, **no Spring Data JPA**.
- POSIX owner-only permissions on vault/audit files where supported.

### App (JavaFX)

- `LiquibaseUiLauncher` → `LiquibaseUiFxApplication` → Spring context → `NavigationShell`.
- Controllers are Spring `@Component` beans; `FXMLLoader` should resolve controllers from the
  application context.
- User-visible strings go in resource bundles (`liquibase-ui-app/src/main/resources/i18n/`), not
  hardcoded English in FXML/controllers (placeholders during early scaffolding should be replaced).
- View-models hold observable JavaFX properties; controllers bind, they do not re-implement domain
  rules.
- First frame must not wait for driver scanning (cold start target ≤ 5s to a usable start screen).

Visual contract for later UI work: `docs/mockups/` (may be gitignored locally) and `docs/v3`+.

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

| Kind               | Pattern                                | Example                                                 |
|--------------------|----------------------------------------|---------------------------------------------------------|
| Test methods       | `method_whenCondition_expectedOutcome` | `execute_whenPreviewNotConfirmed_throwsValidationError` |
| Ports              | interface in `core.port`               | `MigrationEngine`                                       |
| Adapters           | concrete in engine/store               | `UpdateSqlMigrationEngine`, `H2AuditRepository`         |
| JavaFX controllers | `*Controller` in `app.view`            | `PreviewExecuteController`                              |
| FXML               | kebab-case `*-view.fxml`               | `preview-execute-view.fxml`                             |
| i18n keys          | dotted, screen-scoped                  | follow existing `messages_en.properties`                |

### Logging

SLF4J. Log under `~/.liquibase-ui/logs/`. Do not log SQL by default. Do not add telemetry unless a
later spec requires it.

### Dependencies

Pin versions in the parent POM. Do not use Maven version ranges for Liquibase or drivers. New
runtime dependencies need a TECH-level reason; prefer test-scope Testcontainers over shipping extra
engines.

Do **not** apply web-stack Spring Boot patterns (REST, JPA entities as API, OpenAPI) from generic
Spring skills. This app uses Spring as a **desktop DI container**.

---

## 7. Testing

### Stack

- JUnit 5, AssertJ, Mockito.
- ArchUnit is on the BOM for module-boundary tests — add tests when touching dependency rules.
- Testcontainers (PostgreSQL / MySQL family) for engine contract tests; Docker must be available for
  those tests.
- TestFX (or equivalent) when the active spec requires desktop UI tests.

### Where tests live

Mirror main packages under each module’s `src/test/java`.

Core tests should not boot Spring or JavaFX. Engine tests may use Testcontainers. Store tests may
use temp directories and H2.

### Expectations

- Cover domain invariants, error codes, expiration/fingerprint, gate decisions, and redaction.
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
./mvnw clean package
```

Do not add a `timeout` parameter to Maven. If a test run needs Testcontainers, say so and run it; do
not skip integration tests silently unless the user asks.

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
- Do not expand into `liquibase-ui-dist` during v1–v2.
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

Skills exist in **both** `.cursor/skills/` and `.claude/skills/` (same catalog). Load from the tree
of the tool you are running; the content is equivalent.

| When                                                      | Load                                                      |
|-----------------------------------------------------------|-----------------------------------------------------------|
| Any Java change                                           | `code-quality/SKILL.md` if reviewing or refactoring       |
| Spring bootstrap / `@Component` / config                  | `spring-boot/SKILL.md` — **ignore REST/JPA/web chapters** |
| New types, strategies, factories                          | `design-patterns/SKILL.md`                                |
| Coverage, JaCoCo, unit-test commands                      | `jacoco/SKILL.md`                                         |
| JavaFX (FXML, CSS, bindings, FX thread, packaging, shell) | `index.json` then matching `javafx-*` skills              |
| Codebase questions / knowledge graph                      | `graphify/SKILL.md` (`/graphify`)                         |

**JavaFX:** treat skill files as canonical. Verify APIs against official OpenJFX Javadoc (Java 17+ /
JavaFX 21+ patterns; this repo runs JavaFX 25). Do not invent JavaFX APIs or copy
Android/Swing/React patterns.

**Spring Boot skill:** this is a **non-web** desktop process. Do not introduce `@RestController`,
Spring Data JPA, or security filter chains.

---

## 11. What not to do

- Do not add an HTTP API, website, or Electron/web UI.
- Do not put Liquibase, JDBC, or H2 types in `core` or `app`.
- Do not hardcode database passwords or connection strings in tests that could look like real
  secrets; use Testcontainers or clearly fake locals.
- Do not “fix” Liquibase checksums by writing SQL to `DATABASECHANGELOG`.
- Do not reorder environments or bypass promotion gates without going through `EnvironmentService` /
  `PromotionGateService`.
- Do not drive the UI from background threads.
- Do not add Lombok, Kotlin, or a second build system.
- Do not rewrite the module graph to simplify a local task.
- Do not edit markdown the user did not ask for, except `PLAN.md` checkboxes when executing a vibe
  build.

---

## 12. Quick orientation for a new session

1. Read this file.
2. Identify the active spec directory and skim its `PLAN.md` (unchecked tasks).
3. For JavaFX work, open `skills/index.json` and the matching `javafx-*` skills.
4. For architecture questions, prefer `docs/vN/TECH.md` and existing ports/services over guessing.
5. If `graphify-out/graph.json` exists and the question is about how the code relates, query the
   graph rather than rebuilding it.

When unsure, ask. Silent workarounds are worse than a short clarifying question.
