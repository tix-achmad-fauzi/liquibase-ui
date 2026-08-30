# Vibe Coding: 3. Build

## Usage

```
/build spec-directory {SPEC_DIRECTORY}
```

## Arguments

$ARGUMENTS contains:

- 0 → {SPEC_DIRECTORY}

## Skills

Before implementing, read and apply the patterns from these skill files:

- **Always load:**
    - `.claude/skills/spring-boot/SKILL.md` — Spring Boot implementation patterns (controllers,
      services, configuration)
- **Conditionally load (based on the current task scope in PLAN.md):**
    - `.claude/skills/jpa-patterns/SKILL.md` — If the task involves repositories, entities, queries,
      or transactions
    - `.claude/skills/design-patterns/SKILL.md` — If the task involves new components, factories, or
      extensible behavior
    - `.claude/skills/postgresql-pg-trgm/SKILL.md` — If the task involves fuzzy/typo-tolerant
      text search, trigram similarity ranking, pg_trgm extension setup, or GIN/GiST indexes for
      LIKE/ILIKE queries
    - `.claude/skills/spring-data-redis/SKILL.md` — If the task involves Redis integration,
      caching (@Cacheable), pub/sub, distributed locks, RedisTemplate, or Lettuce client
      configuration
    - `.claude/skills/i18n-localization/SKILL.md` — If the task involves i18n, translation
      properties, `getTranslation()`, `LocaleChangeObserver`, locale switching, or RTL support
    - `.claude/skills/opentelemetry-spring-boot-starter/SKILL.md` — If the task involves
      observability, tracing, metrics, logs, `otel.*` configuration, exporters, samplers, or
      OpenTelemetry Spring Boot starter instrumentation tuning
    - `.claude/skills/boot-ui/SKILL.md` — If the task involves BootUI starter integration,
      `/bootui` UI/API behavior, `bootui.*` configuration, MCP endpoint wiring, or advisor scan
      fix-and-rescan flows
    - `.claude/skills/resend/SKILL.md` — If the task involves Resend email sending, Java SDK
      (`com.resend`), domains/API keys, templates, batch/idempotency, or Resend webhooks (Svix)
    - `.claude/skills/xendit/SKILL.md` — If the task involves Xendit invoices, hosted checkout,
      subscription billing, `x-callback-token` webhooks, or billing invoice sync
    - `.claude/skills/index.json` — JavaFX skill catalog; if the task involves JavaFX UI (scenes,
      stages, FXML, CSS, bindings, controls, FX-thread concurrency, packaging, or desktop shell),
      load the matching `javafx-*` skills under `.claude/skills/`

---

## Input

Parse a file paths from: `$ARGUMENT`

- 0 → Specification directory

---

Read PRD.md, TECH.md and PLAN.md from directory $ARGUMENTS[0] of this project before starting
anything.
Confirm your understanding of the current state by listing:

- Which tasks are still unchecked in PLAN.md
- Which tasks are already checked as done
- Any open questions from PLAN.md that are still unanswered

Then implement the first unchecked task only. Follow these rules strictly:

## Rules

- Only modify files listed under the current task's "Files" field in PLAN.md
- Do not refactor, rename, or reorganize anything outside the task scope
- Follow all conventions and patterns described in AGENTS.md
- Follow all technical decisions described in TECH.md
- If you encounter something that contradicts PRD.md, TECH.md, or PLAN.md,
  stop and flag it to me before continuing
- If you are unsure about anything, ask before writing code

## After completing each task

- Run the verification step described in the task's "Verify" field
- Fix any errors or failures before marking the task as done
- Update PLAN.md by marking the completed task checkbox as done: [ ] → [x]
- Show me a summary of what was implemented and what was changed
- Wait for my confirmation before moving to the next task

## If you hit a blocker

- Do not work around it silently
- Stop, describe the blocker clearly, and suggest options for how to resolve it
- Wait for my decision before continuing