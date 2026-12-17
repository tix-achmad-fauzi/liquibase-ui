# CURSOR.md

Cursor-specific operating manual for **liquibase-ui**.

Read **[AGENTS.md](./AGENTS.md) first** and follow it for architecture, safety, modules, Java style,
testing, and git. This file tells Cursor how to load skills, rules, and commands in this repo.

If this file and AGENTS.md conflict on product behavior, **AGENTS.md wins**.

---

## 1. Product in one paragraph

Liquibase GUI run as a **shared multi-user server**: Java 25, **Vaadin Flow 25.3.7** (Aura theme),
**Spring Boot 4.1.x servlet app** (embedded Tomcat, Spring Security form login, roles `ADMIN` /
`OPERATOR`), Liquibase OSS 4.x. Maven modules: `liquibase-ui-core` (ports/use-cases),
`liquibase-ui-engine` (Liquibase/JDBC/classloaders/runtime), `liquibase-ui-store`
(YAML/vault/H2 audit/H2 users), `liquibase-ui-cli` (headless), `liquibase-ui-app` (Vaadin UI,
security, wiring), `liquibase-ui-dist` (executable JAR assembly). Specs live in `docs/vN/`. **v7 is
the active implementation** (JavaFX → Vaadin; [ADR-028](./docs/adr/ADR-028.md),
[ADR-029](./docs/adr/ADR-029.md)); v1–v6 are implemented.

This is **not** a REST project. The HTTP surface is the Vaadin app plus `/actuator/health` only.
Until v7 PLAN Task 4 lands, the legacy JavaFX shell is still in `liquibase-ui-app`; do not extend
it.

---

## 2. Cursor layout

```text
.cursor/
├── rules/
│   └── javafx-skills.mdc          # legacy always-on JavaFX rule (applies to legacy code only)
├── skills/                        # Cursor skill bodies
│   ├── index.json                 # legacy JavaFX skill catalog
│   ├── javafx-*/SKILL.md          # legacy (history only)
│   ├── spring-boot/
│   ├── code-quality/
│   ├── design-patterns/
│   ├── jacoco/
│   └── graphify/
└── commands/                      # slash commands (vibe + git + tests)
```

The **Vaadin skills exist only under `.claude/skills/`** today (not yet mirrored into
`.cursor/skills/`). In Cursor, read them from `.claude/skills/<name>/SKILL.md`. For the other
skills, prefer `.cursor/` paths. Do not fork skill content between the two trees in a one-off edit;
keep them aligned.

`.cursor/rules/javafx-skills.mdc` predates v7. Follow it only when reading legacy JavaFX code (via
`git show 25bd274:<path>`); it does not apply to new Vaadin work.

---

## 3. Skill loading protocol

**Do not generate Vaadin, Spring, coverage, or review output until the relevant skills are read.**
Announcing a skill without reading it is not enough.

### Always consider

| Task                                                        | Skill path                                                                             |
|-------------------------------------------------------------|----------------------------------------------------------------------------------------|
| Vaadin UI (see catalog below)                               | `.claude/skills/<vaadin-skill>/SKILL.md`                                               |
| Spring beans, config, bootstrap                             | `.cursor/skills/spring-boot/SKILL.md` (skip REST/JPA/OpenAPI chapters)                 |
| Code review / refactor                                      | `.cursor/skills/code-quality/SKILL.md`                                                 |
| New extensibility (Strategy, Factory, …)                    | `.cursor/skills/design-patterns/SKILL.md`                                              |
| JaCoCo / 100% branch coverage / unit-test commands          | `.cursor/skills/jacoco/SKILL.md`                                                       |
| Architecture / “how does X connect to Y”                    | `.cursor/skills/graphify/SKILL.md` — if `graphify-out/graph.json` exists, **query before rebuilding** |

### Vaadin catalog (under `.claude/skills/`)

Load by trigger, not all at once:

| Skill                       | Use when                                                  |
|-----------------------------|-----------------------------------------------------------|
| `views-and-navigation`      | `@Route`, `AppLayout`, `SideNav`, navigation, parameters  |
| `vaadin-layouts`            | `HorizontalLayout` / `VerticalLayout`, sizing, alignment  |
| `reusable-components`       | splitting views, `Composite`, shared components           |
| `responsive-layouts`        | narrow screens, breakpoints                               |
| `data-providers`            | `Grid`, lazy loading, sorting, filtering                  |
| `forms-and-validation`      | `Binder`, validators, converters                          |
| `signals`                   | reactive UI state                                         |
| `i18n-localization`         | `I18NProvider`, `getTranslation`                          |
| `theming`                   | Aura setup, color scheme, tokens                          |
| `vaadin-aura-design-system` | Aura variants and `--aura-*` properties                   |
| `security`                  | `VaadinSecurityConfigurer`, login view, roles, logout     |
| `ui-unit-testing`           | browserless UI unit tests                                 |

This repository uses **Vaadin 25.3.7 (Flow only) / Java 25**. Verify APIs against the official
Vaadin 25 docs; do not invent methods or mix in Hilla/React, Swing or JavaFX patterns.

Generic Spring Boot and security skill content about REST, JPA repositories, OpenAPI and OAuth2
**does not apply**. Spring Security is used for form login and two roles only (ADR-029).

---

## 4. Slash commands

Commands are defined in `.cursor/commands/`. Skill lists inside those files that say
`.cursor/skills/...` are correct for Cursor, except Vaadin skills, which live in `.claude/skills/`.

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

Always pass a spec directory: `/vibe-plan docs/v7`, never the repo root.

`/vibe-build` already requires following AGENTS.md. Extra Cursor constraints:

- Only modify files listed in the current task’s **Files** field.
- After verify, update `PLAN.md` checkboxes.
- Wait for user confirmation before the next task unless they invoked `/vibe-build-all`.
- The command's "load JavaFX skills" step applies only to legacy JavaFX code; for v7 UI tasks load
  the Vaadin skills from §3.

### Tests

| Command                | Role                                          |
|------------------------|-----------------------------------------------|
| `/create-unit-test`    | New test class; target strong JaCoCo coverage |
| `/fix-unit-test`       | Repair tests / close coverage gaps            |
| `/generate-test-cases` | Write `TEST-CASES.md` from PRD + source class |

For Vaadin views and components use `ui-unit-testing` (browserless). Ignore command skill bullets
that refer to BootUI, Resend, Xendit, OpenTelemetry, Redis, JPA or TestBench — those are leftover
templates and **are not part of this repo**.

### Git

| Command                  | Role                                                            |
|--------------------------|-----------------------------------------------------------------|
| `/commit`                | Conventional emoji commit; runs `mvn clean package` first       |
| `/commit-no-compile`     | Same commit flow without Maven                                  |
| `/commit-proper-message` | Rewrite a commit message (Chris Beams); only when the user asks |

Do not commit unless the user asked. Do not `--no-verify` unless they asked.

---

## 5. Cursor-specific workflow

1. **Identify spec directory** (`docs/v7` unless the user names another).
2. **Read** `PRD.md`, `TECH.md`, `PLAN.md` for that version when implementing features.
3. **Load skills** per section 3 (Vaadin skills for anything under `liquibase-ui-app` UI).
4. **Respect module boundaries** in AGENTS.md §3. `core` stays free of Vaadin/Spring/Spring
   Security/JavaFX/Liquibase/H2; `engine`, `store`, `cli` stay free of Vaadin and Spring Security.
5. **Safety:** no `drop-all`, no direct `DATABASECHANGELOG` writes, no secrets in YAML, logs or the
   browser, no REST endpoints, preview before execute, slow I/O off Vaadin request threads,
   server-side role checks. Full list: AGENTS.md §4.
6. **Verify** with `./mvnw test` (or the module `-pl` the task names). Testcontainers tests need
   Docker.
7. **PLAN.md** is the checklist; keep it honest.

### Vaadin work in this repo

- Views: `@Route` classes named `*View` in `app.view.<screen>`, inside the single `MainLayout`
  (`AppLayout`); destinations registered in `NavigationRegistry`. Load `views-and-navigation`.
- Access: `@RolesAllowed("ADMIN")` or `@PermitAll`, plus server-side checks for ADMIN-only actions.
  Load `security`.
- Per-user state: `@VaadinSessionScope` beans (`ProjectSession`).
- Background work: `BackgroundTasks` on the bounded executor, results via `UI.access` with `@Push`.
  Never block a request thread with Liquibase, JDBC or Git.
- Grids: load `data-providers`; forms: `forms-and-validation`.
- Strings: `src/main/resources/i18n/messages_en.properties` via `MessagesI18nProvider` — load
  `i18n-localization`.
- Styles: Aura + `src/main/resources/META-INF/resources/styles/liquibase-ui.css` tokens — load `theming` and
  `vaadin-aura-design-system`.
- Mockup-faithful screens: `docs/mockups/` + `docs/v7`.

### Browser verification

Verify with browserless UI unit tests and `@SpringBootTest`. A runtime smoke check is
`java -jar …` plus `curl -sI http://127.0.0.1:8080/login`. Use browser tools only when the user
asks, and say what you could not click through.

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

- Do not follow REST/JPA/OpenAPI/OAuth2 examples from `spring-boot` or `security` skills in
  production code.
- Do not invent Vaadin APIs.
- Do not extend the legacy JavaFX code.
- Do not edit `.claude/**` and `.cursor/**` out of sync for the same skill unless the user asked for
  a one-sided change.
- Do not touch `liquibase-ui-dist` outside a PLAN task that lists it.
- Do not expand `/vibe-build` into unrelated refactors.

For invariants, testing, commit policy, and package map, see [AGENTS.md](./AGENTS.md).
