# Vibe Coding: 2. Plan

## Usage

```
/plan {SPEC_DIRECTORY}
```

## Arguments

$ARGUMENTS contains:

- 0 → {SPEC DIRECTORY}

## Skills

Before planning, read and apply the patterns from these skill files:

- **Always load:**
    - `.cursor/skills/spring-boot/SKILL.md` — Spring Boot layered architecture, APIs, and
      implementation conventions
    - `.cursor/skills/design-patterns/SKILL.md` — Extensible design (Builder, Factory, Strategy,
      etc.) when relevant to the feature
- **Conditionally load (when search or indexing is in scope):**
    - `.cursor/skills/jacoco/SKILL.md` — If planning includes coverage gates, branch-coverage goals,
      or reporting requirements
    - `.cursor/skills/index.json` — JavaFX skill catalog; if the task involves JavaFX UI (scenes,
      stages, FXML, CSS, bindings, controls, FX-thread concurrency, packaging, or desktop shell),
      load the matching `javafx-*` skills under `.cursor/skills/`

---

Based on PRD.md, TECH.md from directory $ARGUMENTS[0] of this project,
create a detailed implementation plan for this feature. Structure the plan as follows:

## Summary

A brief paragraph describing what will be built and why, in your own words.
If your understanding differs from or contradicts anything in PRD.md or TECH.md,
flag it explicitly before proceeding.

## Assumptions

List any assumptions you are making that are not explicitly stated in the
documents.
If there are ambiguities that could affect implementation, call them out here
so I can clarify before you start coding.

## Impact analysis

- Files to be created (with purpose of each)
- Files to be modified (with reason for each change)
- Files that must NOT be touched
- New dependencies or packages required

## Implementation steps

Break the work into small, sequential, reviewable tasks.
Format each task as a Markdown checkbox so progress can be tracked:

- [ ] Task 1: [title]
    - What: [what will be implemented]
    - Files: [which files are affected]
    - Verify: [how to confirm it works before moving on]

- [ ] Task 2: [title]
    - What: [what will be implemented]
    - Files: [which files are affected]
    - Verify: [how to confirm it works before moving on]

(continue for all tasks)

## Edge cases and risks

List potential edge cases, failure scenarios, or technical risks identified
from TECH.md and the codebase. For each, note how it will be handled.

## Test plan"

For each acceptance criterion in PRD.md, describe exactly how it will be tested.
Map each criterion to a specific task number from the implementation steps
above.
Format each as a checkbox so validation progress can be tracked:

- [ ] AC1: [acceptance criterion copied exactly from PRD.md]
    - Tested in: Task [number]
    - How: [verification method]

## Open questions

List anything that needs my input or decision before or during implementation.

---

Do not write any code yet. Present the plan and wait for my approval.
I will either confirm to proceed, request changes, or answer your open
questions.
Once I approve, save the plan as PLAN.md in the directory $ARGUMENTS[0] of this project.