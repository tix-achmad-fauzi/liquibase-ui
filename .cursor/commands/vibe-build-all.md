# Vibe Coding: 3. Build All

## Usage

```
/build-all spec-directory {SPEC_DIRECTORY}
```

## Arguments

$ARGUMENTS contains:

- 0 → {SPEC_DIRECTORY}

## Skills

Before implementing, read and apply the patterns from these skill files:

- **Always load:**
    - `.cursor/skills/spring-boot/SKILL.md` — Spring Boot implementation patterns (controllers,
      services, configuration)
- **Conditionally load (based on each task's scope in PLAN.md):**
    - `.cursor/skills/design-patterns/SKILL.md` — If the task involves new components, factories, or
      extensible behavior
    - `.cursor/skills/jacoco/SKILL.md` — If the task involves coverage targets, branch coverage, or
      JaCoCo gate/config updates
    - `.cursor/skills/index.json` — JavaFX skill catalog; if the task involves JavaFX UI (scenes,
      stages, FXML, CSS, bindings, controls, FX-thread concurrency, packaging, or desktop shell),
      load the matching `javafx-*` skills under `.cursor/skills/`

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

Then implement **every unchecked task** in PLAN.md order, one after another, without waiting for
confirmation between tasks. Follow these rules strictly:

## Rules

- Process tasks in the order they appear in PLAN.md (do not skip ahead or reorder)
- For each task, only modify files listed under that task's "Files" field in PLAN.md
- Do not refactor, rename, or reorganize anything outside the current task's scope
- Follow all conventions and patterns described in AGENTS.md
- Follow all technical decisions described in TECH.md
- If you encounter something that contradicts PRD.md, TECH.md, or PLAN.md,
  stop and flag it to me before continuing
- If you are unsure about anything that blocks a correct implementation, ask before writing code
- Do **not** pause for confirmation after each task — continue to the next unchecked task
  automatically until all are done or a blocker stops the run

## After completing each task

- Run the verification step described in the task's "Verify" field
- Fix any errors or failures before marking the task as done
- Update PLAN.md by marking the completed task checkbox as done: [ ] → [x]
- Briefly note what was implemented (keep it short; full rollup comes at the end)
- Immediately proceed to the next unchecked task

## After all tasks are complete (or the run stops)

- Show a consolidated summary: tasks completed, files changed, verifications run, and any
  remaining unchecked tasks
- If the run stopped early, list what was done and what is still pending

## If you hit a blocker

- Do not work around it silently
- Stop, describe the blocker clearly, and suggest options for how to resolve it
- Wait for my decision before continuing
- Do not mark the blocked task as done; leave later tasks unchecked
