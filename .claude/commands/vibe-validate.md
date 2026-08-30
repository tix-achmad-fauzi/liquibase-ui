# Vibe Coding: 4. Validate

## Usage

```
/validate {SPEC_DIRECTORY}
```

## Arguments

$ARGUMENTS contains:

- 0 → {SPEC DIRECTORY}

## Skills

Before validating, read and apply the patterns from these skill files:

- **Always load:**
    - `.claude/skills/spring-boot/SKILL.md` — Overall Spring Boot conventions
    - `.claude/skills/spring-boot/references/testing.md` — Unit, slice, and integration testing
      patterns for verification steps
- **Conditionally load:**
    - `.claude/skills/i18n-localization/SKILL.md` — If acceptance criteria cover i18n,
      translation keys, locale switching, or RTL behavior
    - `.claude/skills/opentelemetry-spring-boot-starter/SKILL.md` — If acceptance criteria cover
      telemetry behavior (spans, metrics, logs), `otel.*` settings, exporter wiring, or
      instrumentation enable/disable expectations
    - `.claude/skills/boot-ui/SKILL.md` — If acceptance criteria include BootUI setup or behavior,
      `/bootui` and `/bootui/api/**` paths, `bootui.*` configuration, or BootUI MCP/advisor flows
    - `.claude/skills/resend/SKILL.md` — If acceptance criteria cover email delivery, Resend SDK
      usage, webhook events (bounce/complaint/delivered), or idempotent send behavior
    - `.claude/skills/xendit/SKILL.md` — If acceptance criteria cover Xendit payment confirmation,
      invoice PAID status, webhook security, or billing reconciliation
    - `.claude/skills/index.json` — JavaFX skill catalog; if acceptance criteria cover JavaFX UI,
      FXML/CSS, bindings, FX-thread behavior, packaging, or desktop shell, load the matching
      `javafx-*` skills under `.claude/skills/`

---

Read PRD.md, TECH.md and PLAN.md from directory $ARGUMENTS[0] of this project before starting
anything.

## Validation steps

Go through each acceptance criterion in the Test plan section of PLAN.md
one by one and verify whether it is fully met by the current implementation.

For each criterion:

- Check the relevant files and code that were implemented
- Run the verification method described in the Test plan
- Mark it as done if fully met: [ ] → [x]
- If partially met or not met, describe exactly what is missing or broken

## Summary report

After going through all criteria, produce a summary with three sections:

- Fully met: list all passing criteria
- Partially met: list criteria with gaps and what is missing
- Not met: list failing criteria and what needs to be implemented

## Next steps

- If all criteria are fully met, confirm the feature is complete and
  suggest a final code review checklist based on AGENTS.md conventions
- If any criteria are partially met or not met, create a list of
  remediation tasks and ask for my confirmation before implementing them
- Update PLAN.md to reflect the final validation state of all checkboxes

Do not fix anything yet. Present the validation report and wait for
my confirmation before making any changes.