# CURSOR.md

Cursor-specific operating manual for **liquibase-ui**.

Read **[AGENTS.md](./AGENTS.md) first** and follow it for architecture, safety, modules, Java style,
testing, and git. This file tells Cursor how to load skills, rules, and commands in this repo.

If this file and AGENTS.md conflict on product behavior, **AGENTS.md wins**.

---

## 1. Product in one paragraph

Desktop Liquibase GUI (Java 25, JavaFX 25, Spring Boot 4 with `WebApplicationType.NONE`, Liquibase
OSS 4.x). Maven modules: `liquibase-ui-core` (ports/use-cases), `liquibase-ui-engine` (
Liquibase/JDBC/classloaders), `liquibase-ui-store` (YAML/vault/H2 audit), `liquibase-ui-app` (
JavaFX), `liquibase-ui-dist` (packaging, later). Specs live in `docs/vN/`. **v2 is the active
implementation**; v1 is the foundation.

This is **not** a Spring Web / REST project. Do not add HTTP endpoints.

---

## 2. Cursor layout

```text
.cursor/
├── rules/
│   └── javafx-skills.mdc          # always-on: load JavaFX skills before UI code
├── skills/                        # canonical skill bodies for Cursor
│   ├── index.json                 # JavaFX skill catalog
│   ├── javafx-*/SKILL.md
│   ├── spring-boot/
│   ├── code-quality/
│   ├── design-patterns/
│   ├── jacoco/
│   ├── data-providers/
│   └── graphify/
└── commands/                      # slash commands (vibe + git + tests)
```

A parallel copy of skills/commands lives under `.claude/` for Claude Code. **Prefer `.cursor/` paths
while running in Cursor.** Do not fork skill content between the two trees in a one-off edit; keep
them aligned.

Always-on Cursor rule: `.cursor/rules/javafx-skills.mdc` — for any JavaFX task, read
`.cursor/skills/index.json`, then the matching `javafx-*` SKILL.md files, then verify APIs against
OpenJFX Javadoc.

---

## 3. Skill loading protocol

**Do not generate JavaFX, Spring, coverage, or review output until the relevant skills are read.**
Announcing a skill without reading it is not enough.

### Always consider

| Task                                                        | Skill path under `.cursor/skills/`                                                     |
|-------------------------------------------------------------|----------------------------------------------------------------------------------------|
| JavaFX UI, FXML, CSS, stage, bindings, FX thread, packaging | `index.json` → matching `javafx-*/SKILL.md`                                            |
| Spring `@Component`, config, bootstrap                      | `spring-boot/SKILL.md` (skip web/JPA/REST chapters)                                    |
| Code review / refactor                                      | `code-quality/SKILL.md`                                                                |
| New extensibility (Strategy, Factory, …)                    | `design-patterns/SKILL.md`                                                             |
| JaCoCo / 100% branch coverage / unit-test commands          | `jacoco/SKILL.md`                                                                      |
| Architecture / “how does X connect to Y”                    | `graphify/SKILL.md` — if `graphify-out/graph.json` exists, **query before rebuilding** |

### JavaFX catalog (from `index.json`)

Load by trigger, not all at once:

| Skill                                    | Use when                               |
|------------------------------------------|----------------------------------------|
| `javafx-application-lifecycle`           | startup, primary stage, shutdown       |
| `javafx-architecture-frameworks`         | MVVM vs controllers, DI, shell         |
| `javafx-concurrency-services`            | `Task` / `Service`, FX thread          |
| `javafx-desktop-shell-integration`       | workbench, tabs, persisted layout      |
| `javafx-devtools-inspection-debugging`   | CSS/scene debugging                    |
| `javafx-ecosystem-controls-productivity` | third-party controls                   |
| `javafx-file-workflows-search`           | FileChooser, import/export             |
| `javafx-forms-validation-preferences`    | forms, validation, preferences         |
| `javafx-fxml-controls-css`               | FXML, controller wiring, CSS           |
| `javafx-localization-runtime-language`   | ResourceBundle, locale                 |
| `javafx-properties-bindings`             | observables, bindings                  |
| `javafx-testing-packaging-distribution`  | TestFX, jlink, jpackage                |
| `javafx-theming-icons-styling`           | themes, icons, stylesheet architecture |
| `javafx-ui-layout-navigation`            | panes, navigation, dialogs             |

Baseline in the catalog is Java 17+ / JavaFX 21+. This repository uses **Java 25 / JavaFX 25** —
same APIs; do not invent methods.

Generic Spring Boot skill content about REST, Spring Security filter chains, and JPA repositories *
*does not apply** unless a future spec explicitly adds a server mode (it has not).

---

## 4. Slash commands

Commands are defined in `.cursor/commands/`. Skill lists inside those files that say
`.cursor/skills/...` are correct for Cursor.

### Spec / vibe loop

| Command                 | Role                                                                            |
|-------------------------|---------------------------------------------------------------------------------|
| `/vibe-fetch-context`   | Import PRD/TECH from Confluence into `docs/vN`                                  |
| `/vibe-plan`            | Write `PLAN.md` from `PRD.md` + `TECH.md`                                       |
| `/vibe-build`           | Implement **one** unchecked PLAN task, verify, mark `[x]`, stop                 |
| `/vibe-build-all`       | Continue remaining PLAN tasks (still follow per-task file lists)                |
| `/vibe-validate`        | Check acceptance criteria; **report only**, do not fix until asked              |
| `/vibe-review`          | Review vs AGENTS.md + code-quality skill (`diff` / `all` / `module:` / `file:`) |
| `/vibe-lessons-learned` | Capture lessons into the spec directory                                         |

Always pass a spec directory: `/vibe-plan docs/v2`, never the repo root.

`/vibe-build` already requires following AGENTS.md. Extra Cursor constraints:

- Only modify files listed in the current task’s **Files** field.
- After verify, update `PLAN.md` checkboxes.
- Wait for user confirmation before the next task unless they invoked `/vibe-build-all`.

### Tests

| Command                | Role                                          |
|------------------------|-----------------------------------------------|
| `/create-unit-test`    | New test class; target strong JaCoCo coverage |
| `/fix-unit-test`       | Repair tests / close coverage gaps            |
| `/generate-test-cases` | Write `TEST-CASES.md` from PRD + source class |

Ignore command skill bullets that refer to Vaadin, BootUI, Resend, Xendit, or OpenTelemetry — those
are leftover templates and **are not part of this repo**. For UI tests, use
`javafx-testing-packaging-distribution` instead.

### Git

| Command                  | Role                                                            |
|--------------------------|-----------------------------------------------------------------|
| `/commit`                | Conventional emoji commit; runs `mvn clean package` first       |
| `/commit-no-compile`     | Same commit flow without Maven                                  |
| `/commit-proper-message` | Rewrite a commit message (Chris Beams); only when the user asks |

Do not commit unless the user asked. Do not `--no-verify` unless they asked.

---

## 5. Cursor-specific workflow

1. **Identify spec directory** (`docs/v2` unless the user names another).
2. **Read** `PRD.md`, `TECH.md`, `PLAN.md` for that version when implementing features.
3. **Load skills** per section 3 (especially JavaFX `index.json` for anything under
   `liquibase-ui-app`).
4. **Respect module boundaries** in AGENTS.md §3. `core` stays free of JavaFX/Spring/Liquibase/H2.
5. **Safety:** no `drop-all`, no direct `DATABASECHANGELOG` writes, no secrets in YAML, no HTTP
   server, preview before execute, I/O off the FX thread. Full list: AGENTS.md §4.
6. **Verify** with `./mvnw test` (or the module `-pl` the task names). Testcontainers tests need
   Docker.
7. **PLAN.md** is the checklist; keep it honest.

### JavaFX work in this repo

- Controllers: Spring `@Component`, constructor injection, `@FXML` fields.
- State: `ProjectStateViewModel` and JavaFX properties/bindings — load `javafx-properties-bindings`.
- Layout/navigation: `NavigationShell` — load `javafx-ui-layout-navigation` and
  `javafx-desktop-shell-integration` when changing the shell.
- Background work: application `ExecutorService` + `Platform.runLater` — load
  `javafx-concurrency-services`. Do not block the FX thread with Liquibase or JDBC.
- Strings: `src/main/resources/i18n/messages_en.properties` — load
  `javafx-localization-runtime-language`.
- Styles: `src/main/resources/css/app.css` — load `javafx-theming-icons-styling` and
  `javafx-fxml-controls-css`.
- Mockup-faithful screens: `docs/v3` + `docs/mockups/` when that milestone is active.

### Browser verification

This is a **JavaFX desktop app**, not a web app. Do not use browser tools to “verify UI”. Verify
with tests, TestFX when present, or by describing how to launch `liquibase-ui-app`. Say what you
could not click through.

---

## 6. Build cheatsheet

```text
./mvnw -DskipTests validate
./mvnw test
./mvnw -pl liquibase-ui-core,liquibase-ui-engine,liquibase-ui-store,liquibase-ui-app test
./mvnw clean package
```

Parent coordinates: `io.github.liquibaseui:liquibase-ui:0.1.0-SNAPSHOT`. Compiler release **25**.

---

## 7. Graphify in Cursor

Use `.cursor/skills/graphify/SKILL.md` when the user runs `/graphify` or asks how the codebase is
structured.

- If `graphify-out/graph.json` exists and the question is navigational, **query the graph**; do not
  rebuild.
- `graphify-out/` is gitignored.
- graphify does not need an Anthropic/OpenAI key; do not block on one.

---

## 8. Do not

- Do not follow REST/JPA examples from `spring-boot` skills in production code.
- Do not invent JavaFX APIs.
- Do not edit `.claude/**` and `.cursor/**` out of sync for the same skill unless the user asked for
  a one-sided change.
- Do not start v3 mockup retrofits or v4 jpackage work during a v2 PLAN task.
- Do not expand `/vibe-build` into unrelated refactors.

For invariants, testing, commit policy, and package map, see [AGENTS.md](./AGENTS.md).
