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

Desktop Liquibase GUI: Java 25, JavaFX 25, Spring Boot 4 (`WebApplicationType.NONE`), Liquibase OSS
4.x. Modules: `liquibase-ui-core`, `liquibase-ui-engine`, `liquibase-ui-store`, `liquibase-ui-app`,
`liquibase-ui-dist`. Versioned specs in `docs/vN/`. **v2 is the active implementation**; v1 is
largely in place; v3+ is planned.

Not a web service. Do not add Spring MVC, REST, or Actuator.

---

## 2. Claude layout

```text
.claude/
├── CLAUDE.md                      # short always-apply: graphify + JavaFX catalog
├── mcp.json
├── skills/                        # canonical skill bodies for Claude Code
│   ├── index.json
│   ├── javafx-*/
│   ├── spring-boot/
│   ├── code-quality/
│   ├── design-patterns/
│   ├── jacoco/
│   ├── data-providers/
│   └── graphify/
└── commands/                      # slash commands (mirrors .cursor/commands)
```

Cursor has a parallel tree under `.cursor/`. **While running as Claude Code, load `.claude/skills`
and `.claude/commands`.** Do not copy a skill into only one tree during a routine change.

---

## 3. Skills — load before coding

When the user types `/graphify`, read `.claude/skills/graphify/SKILL.md` **before doing anything
else**.

When the task involves JavaFX (UI, FXML, CSS, scenes, stages, bindings, controls, FX-thread
concurrency, packaging, desktop shell):

1. Read `.claude/skills/index.json`.
2. Read every matching `javafx-*` SKILL.md under `.claude/skills/`.
3. Verify concrete APIs against official OpenJFX Javadoc (Java 17+ / JavaFX 21+ patterns; this repo
   uses JavaFX 25).
4. Do not invent JavaFX APIs or mix in Swing/Android/React patterns.

### Skill map

| When                                    | Path under `.claude/skills/`                                             |
|-----------------------------------------|--------------------------------------------------------------------------|
| `/graphify` or codebase graph questions | `graphify/SKILL.md`                                                      |
| JavaFX                                  | `index.json` then matching `javafx-*/SKILL.md`                           |
| Spring beans / bootstrap                | `spring-boot/SKILL.md` — **ignore REST, JPA, and web security chapters** |
| Review / refactor                       | `code-quality/SKILL.md`                                                  |
| New factories/strategies                | `design-patterns/SKILL.md`                                               |
| Coverage / unit-test commands           | `jacoco/SKILL.md`                                                        |

### JavaFX skills (catalog)

`javafx-application-lifecycle`, `javafx-architecture-frameworks`, `javafx-concurrency-services`,
`javafx-desktop-shell-integration`, `javafx-devtools-inspection-debugging`,
`javafx-ecosystem-controls-productivity`, `javafx-file-workflows-search`,
`javafx-forms-validation-preferences`, `javafx-fxml-controls-css`,
`javafx-localization-runtime-language`, `javafx-properties-bindings`,
`javafx-testing-packaging-distribution`, `javafx-theming-icons-styling`,
`javafx-ui-layout-navigation`.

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
wins for implementation defaults; flag PRD mismatches.

### Tests

```text
/create-unit-test {Source.java} {Test.java}
/fix-unit-test {Source.java} {Test.java}
```

Load jacoco + spring-boot testing references. Ignore leftover template skills (Vaadin, BootUI,
Resend, Xendit, OpenTelemetry) — they are not in this repository. For JavaFX classes, load
`javafx-testing-packaging-distribution`.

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

Claude Code tends to over-apply web Spring patterns and to edit extra files. Counter that:

1. **Desktop DI only.** `LiquibaseUiFxApplication` boots Spring with
   `.web(WebApplicationType.NONE).headless(false)`. No `@RestController`.
2. **Ports and adapters.** New Liquibase behavior belongs in `engine` behind a `core` port. New
   persistence belongs in `store`. New screens belong in `app` and call core services only.
3. **Typed errors.** Throw `CoreException(ErrorCode, message)` (with cause when wrapping). Map
   engine failures through existing classifiers.
4. **FX thread.** JDBC and Liquibase stay off the application thread. Use the injected
   `ExecutorService` and `Platform.runLater` / JavaFX `Task`.
5. **i18n.** Add keys to `liquibase-ui-app/src/main/resources/i18n/messages_en.properties`; do not
   hardcode new user-facing English in FXML.
6. **PLAN.md discipline.** Do not mark tasks done without the stated Verify step. Do not implement
   v3/v4 files during a v2 task.
7. **Spec directory.** Default active milestone is `docs/v2` unless the user or command names
   another.
8. **PRD vs TECH.** TECH is implementation authority; tell the user when they diverge.

Hard safety (full list in AGENTS.md §4): no `drop-all`; no direct writes to Liquibase tracking
tables; no secrets in `liquibase-ui.yaml` or logs; mandatory preview; Liquibase remains the
executor; isolated drivers use `Driver.connect()` not `DriverManager`; mutating operations take
`ConnectionOperationLock`.

---

## 7. Package map

```text
io.github.liquibaseui.core
  domain/{project,changelog,operation,overview}
  port, service, error, security

io.github.liquibaseui.engine
  liquibase/{changelog,execution,preview,status}
  artifact, jdbc, error

io.github.liquibaseui.store
  project, vault, audit

io.github.liquibaseui.app
  bootstrap, config, navigation, view, viewmodel
```

Resources: `liquibase-ui-app/src/main/resources/fxml/`, `css/app.css`, `i18n/`.

---

## 8. Build and test

```text
./mvnw -DskipTests validate
./mvnw test
./mvnw -pl liquibase-ui-core test
./mvnw clean package
```

Use the Maven Wrapper. Java 25. Engine Testcontainers tests need Docker. Do not add a `timeout` flag
to Maven.

This is not a browser app: do not use web-browser verification. Prefer `./mvnw test` and, for UI,
TestFX when the spec requires it.

---

## 9. Subagents and exploration

- For “where is X?” / architecture questions with an existing graph: **graphify query**, not a
  speculative full-repo read.
- For broad codebase exploration without a graph, a focused grep/glob on `liquibase-ui-core` ports
  and `docs/vN/TECH.md` beats reading every controller.
- Do not dispatch read-only explore subagents to write graphify chunk files; graphify semantic
  extraction requires a general-purpose agent that can write.

---

## 10. Do not

- Do not follow REST/OpenAPI examples from the Spring Boot skill.
- Do not ask the user for graphify API keys.
- Do not rebuild graphify on every question when `graphify-out/graph.json` exists.
- Do not implement `liquibase-ui-dist` packaging before v4.
- Do not edit other `docs/vN` trees except for accurate cross-links.
- Do not commit unless asked.

Canonical conventions: [AGENTS.md](./AGENTS.md). Cursor companion: [CURSOR.md](./CURSOR.md).
