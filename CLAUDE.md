# CLAUDE.md

Guidance for **Claude Code** (and other Claude-based agents) in **liquibase-ui**.

Read **[AGENTS.md](./AGENTS.md) first** and follow it for architecture, safety, modules, Java style,
testing, and git. This file tells Claude how to load skills and commands from `.claude/`, and how to
use graphify.

A short always-on note also lives at [`.claude/CLAUDE.md`](./.claude/CLAUDE.md). Keep it consistent
with this file.

If this file and AGENTS.md conflict on product behavior, **AGENTS.md wins**.

---

## 1. Product in one paragraph

Liquibase GUI run as a **shared multi-user server**: Java 25, **Vaadin Flow 25.3.7** (Aura theme),
**Spring Boot 4.1.x servlet app** (embedded Tomcat, Spring Security form login, roles `ADMIN` /
`OPERATOR`), Liquibase OSS 4.x. Modules: `liquibase-ui-core`, `liquibase-ui-engine`,
`liquibase-ui-store`, `liquibase-ui-cli`, `liquibase-ui-app`, `liquibase-ui-dist`. Versioned specs in
`docs/vN/`. **v7 is the active implementation** (JavaFX → Vaadin, see
[ADR-028](./docs/adr/ADR-028.md) / [ADR-029](./docs/adr/ADR-029.md)); v1–v6 are implemented.

The HTTP surface is the Vaadin app plus `/actuator/health` only. Do not add REST, Spring MVC
controllers, OpenAPI, or other Actuator endpoints.

Until v7 PLAN Task 4 lands, `liquibase-ui-app` still contains the legacy JavaFX shell; do not
extend it.

---

## 2. Claude layout

```text
.claude/
├── CLAUDE.md                      # short always-apply: graphify + Vaadin skills
├── mcp.json
├── skills/                        # canonical skill bodies for Claude Code
│   ├── views-and-navigation/, vaadin-layouts/, reusable-components/, responsive-layouts/
│   ├── data-providers/, forms-and-validation/, signals/, i18n-localization/
│   ├── theming/, vaadin-aura-design-system/, security/, ui-unit-testing/
│   ├── spring-boot/, code-quality/, design-patterns/, jacoco/, graphify/
│   ├── index.json + javafx-*/     # legacy JavaFX catalog (history only)
│   └── …                          # unrelated template skills (ignore, see §3)
└── commands/                      # slash commands (mirrors .cursor/commands)
```

Cursor has a parallel tree under `.cursor/`, but the Vaadin skills currently exist **only** under
`.claude/skills/`. **While running as Claude Code, load `.claude/skills` and `.claude/commands`.**
Do not copy a skill into only one tree during a routine change.

---

## 3. Skills — load before coding

When the user types `/graphify`, read `.claude/skills/graphify/SKILL.md` **before doing anything
else**.

When the task involves the Vaadin UI (views, routes, `AppLayout`, components, grids, forms,
bindings, push/`UI.access`, theme, i18n, login/roles, UI tests):

1. Read every matching Vaadin SKILL.md from the map below under `.claude/skills/`.
2. Verify concrete APIs against the official Vaadin 25 documentation and Javadoc (this repo uses
   Vaadin 25.3.7, Flow only).
3. Do not invent Vaadin APIs or mix in Hilla/React, Swing or JavaFX patterns.

### Skill map

| When                                    | Path under `.claude/skills/`                                                               |
|-----------------------------------------|--------------------------------------------------------------------------------------------|
| `/graphify` or codebase graph questions | `graphify/SKILL.md`                                                                        |
| Views, routes, shell, navigation        | `views-and-navigation`, `vaadin-layouts`, `reusable-components`, `responsive-layouts`      |
| Grids, lazy data                        | `data-providers`                                                                           |
| Forms, `Binder`, validation             | `forms-and-validation`                                                                     |
| Reactive state                          | `signals`                                                                                  |
| i18n / `I18NProvider`                   | `i18n-localization`                                                                        |
| Aura theme, tokens, dark mode           | `theming`, `vaadin-aura-design-system`                                                     |
| Login, roles, `VaadinSecurityConfigurer`| `security` — form login only, **ignore OAuth2/OIDC chapters**                              |
| Vaadin UI tests                         | `ui-unit-testing` (browserless)                                                            |
| Spring beans / bootstrap                | `spring-boot/SKILL.md` — **ignore REST, JPA and OpenAPI chapters**                         |
| Review / refactor                       | `code-quality/SKILL.md`                                                                    |
| New factories/strategies                | `design-patterns/SKILL.md`                                                                 |
| Coverage / unit-test commands           | `jacoco/SKILL.md`                                                                          |

**Not applicable here (ignore):** `boot-ui`, `resend`, `opentelemetry-spring-boot-starter`,
`spring-data-redis`, `jpa-patterns`, `postgresql-pg-trgm`, `testbench-testing`,
`client-side-views`, `third-party-components`, `apache-echarts`, `pickr`, `frontend-design`,
`vaadin-design-system` (Lumo), `ponytail/*`.

**Legacy JavaFX skills** (`index.json`, `javafx-*`): load only to understand removed JavaFX code
read via `git show 25bd274:<path>`. Never for new work.

---

## 4. Graphify

Persistent knowledge graph for this repo.

**Fast path:** if `graphify-out/graph.json` exists and the user asks a natural-language question
about the codebase (how X works, what calls Y, data flow), run `graphify query "<question>"` and *
*do not rebuild**.

Rebuild or `--update` only when the user asks, or when the graph is missing and they want it built.

- Output directory `graphify-out/` is gitignored.
- graphify does **not** require `ANTHROPIC_API_KEY` or `OPENAI_API_KEY`. Do not stop to ask for one.
- Optional: `GEMINI_API_KEY` / `GOOGLE_API_KEY` for semantic extraction of docs/images; mention once
  and continue if unset.
- Honesty: never invent edges; prefer AMBIGUOUS.

Useful invocations (full protocol in the skill):

```text
/graphify                         # full pipeline on .
/graphify query "How does ExecutionService use MigrationEngine?"
/graphify path "OperationPlanner" "ExecutionService"
/graphify --update                 # incremental
```

After a full build, summarize God Nodes / Surprising Connections / Suggested Questions from
`GRAPH_REPORT.md` — not the entire report.

---

## 5. Slash commands

Defined in `.claude/commands/`. Command files may still mention `.cursor/skills/` from the shared
template — **translate those paths to `.claude/skills/`** when loading.

### Spec / vibe

```text
/vibe-fetch-context {PRD} {TECH} {docs/vN}
/vibe-plan docs/vN
/vibe-build docs/vN          # one PLAN.md task, then stop
/vibe-build-all docs/vN
/vibe-validate docs/vN       # do not fix until the user confirms
/vibe-review docs/vN [scope]
/vibe-lessons-learned docs/vN
/generate-test-cases docs/vN path/to/Class.java
```

`/vibe-build` must follow AGENTS.md: one task, only listed files, verify, mark PLAN checkbox, stop
for confirmation (unless `/vibe-build-all`). If PRD, TECH, and PLAN disagree, stop and ask. TECH
wins for implementation defaults; flag PRD mismatches. The command's "load JavaFX skills" step
applies only to legacy JavaFX code; for v7 UI tasks load the Vaadin skills from §3.

### Tests

```text
/create-unit-test {Source.java} {Test.java}
/fix-unit-test {Source.java} {Test.java}
```

Load jacoco + spring-boot testing references. For Vaadin views and components, also load
`ui-unit-testing` (browserless). Ignore template skills listed as not applicable in §3.

### Git

```text
/commit
/commit-no-compile
/commit-proper-message {hash}
```

Commit only when the user asks. `/commit` runs `mvn clean package` unless they pass `--no-verify` or
use `/commit-no-compile`.

---

## 6. Implementation rules (Claude-specific emphasis)

Claude Code tends to over-apply generic web Spring patterns and to edit extra files. Counter that:

1. **Vaadin server, not a web API.** `LiquibaseUiApplication` is a servlet Spring Boot app whose
   only job is serving the Vaadin UI. No `@RestController`, `@Controller`, MVC handlers, OpenAPI,
   JPA, or extra Actuator endpoints (health only).
2. **Ports and adapters.** New Liquibase behavior belongs in `engine` behind a `core` port. New
   persistence belongs in `store` (plain JDBC/H2, no Spring Data). New screens belong in
   `app.view.<screen>` and call core services only; wiring of engine/store adapters lives in
   `app.config`.
3. **Typed errors.** Throw `CoreException(ErrorCode, message)` (with cause when wrapping). Map
   engine failures through existing classifiers. Views show `error.<CODE>` i18n messages, never raw
   exception text.
4. **Threads.** JDBC, Liquibase and Git work never runs on a Vaadin request/UI thread. Use
   `BackgroundTasks` (bounded executor with security-context propagation) and update components
   only in `UI.access` with `@Push`.
5. **Security.** `@RolesAllowed("ADMIN")` / `@PermitAll` on views, server-side role checks inside
   ADMIN-only actions, secrets never sent to the browser, passwords only as Argon2id hashes.
6. **i18n.** Add keys to `liquibase-ui-app/src/main/resources/i18n/messages_en.properties` and read
   them with `getTranslation`; no hardcoded user-facing English in Java.
7. **Theme.** Colors only through the Aura/`--lbui-*` token stylesheet in
   `liquibase-ui-app/src/main/resources/META-INF/resources/styles/`.
8. **PLAN.md discipline.** Do not mark tasks done without the stated Verify step. Do not implement
   later-task files early.
9. **Spec directory.** Default active milestone is `docs/v7` unless the user or command names
   another.
10. **PRD vs TECH.** TECH is implementation authority; tell the user when they diverge.

Hard safety (full list in AGENTS.md §4): no `drop-all`; no direct writes to Liquibase tracking
tables; no secrets in `liquibase-ui.yaml`, logs or the browser; mandatory preview; Liquibase remains
the executor; isolated drivers use `Driver.connect()` not `DriverManager`; mutating operations take
`ConnectionOperationLock`; projects confined to the workspace root; no in-app driver upload.

---

## 7. Package map

```text
io.github.liquibaseui.core
  domain/{project,changelog,operation,overview,user}
  port, service, error, security

io.github.liquibaseui.engine
  liquibase/{changelog,execution,preview,status,locks,tools}
  runtime, artifact, jdbc, mongodb, tunnel, git, error

io.github.liquibaseui.store
  project, vault, audit, user, preferences

io.github.liquibaseui.cli

io.github.liquibaseui.app
  bootstrap, config, security, i18n, navigation, layout, session, ui, presentation, service,
  view/<screen>
```

Resources: `liquibase-ui-app/src/main/resources/{application.yaml,logback-spring.xml,i18n/}`,
styles in `liquibase-ui-app/src/main/resources/META-INF/resources/styles/`.

---

## 8. Build and test

```text
./mvnw -DskipTests validate
./mvnw test
./mvnw -pl liquibase-ui-core test
./mvnw -pl liquibase-ui-app -am test
./mvnw clean package
```

**Running or editing the app:** read [liquibase-ui-app/AGENTS.md](./liquibase-ui-app/AGENTS.md)
first. It uses the Vaadin dev loop (`liquibase-ui-app/.vaadin/vaadin-dev status|start|apply`)
instead of `spring-boot:run`. MCP servers (`vaadin`, `playwright`) are in the root `.mcp.json`.

Use the Maven Wrapper. Java 25. Engine Testcontainers tests need Docker. Do not add a `timeout` flag
to Maven.

Verify UI with **browserless UI unit tests** and `@SpringBootTest`, not with a browser. A runtime
smoke check is `java -jar …` plus `curl -sI http://127.0.0.1:8080/login`. Use browser tools only
when the user asks.

---

## 9. Subagents and exploration

- For “where is X?” / architecture questions with an existing graph: **graphify query**, not a
  speculative full-repo read.
- For broad codebase exploration without a graph, a focused grep/glob on `liquibase-ui-core` ports
  and `docs/vN/TECH.md` beats reading every view.
- Do not dispatch read-only explore subagents to write graphify chunk files; graphify semantic
  extraction requires a general-purpose agent that can write.

---

## 10. Do not

- Do not follow REST/OpenAPI/JPA/OAuth2 examples from the Spring Boot or security skills.
- Do not ask the user for graphify API keys.
- Do not rebuild graphify on every question when `graphify-out/graph.json` exists.
- Do not touch `liquibase-ui-dist` outside a PLAN task that lists it; no native installers.
- Do not extend the legacy JavaFX code.
- Do not edit other `docs/vN` trees except for accurate cross-links.
- Do not commit unless asked.

Canonical conventions: [AGENTS.md](./AGENTS.md). Cursor companion: [CURSOR.md](./CURSOR.md).
