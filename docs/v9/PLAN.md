# Implementation Plan — docs/v9 (Rollback SQL per changeset)

> Drafted 2026-12-16. Spec: [PRD.md](./PRD.md), [TECH.md](./TECH.md). Origin: docs/v8 PLAN,
> decided 2026-12-15 ("not built in v8, planned for a later version").
> Format follows `.claude/commands/vibe-plan.md`. Not started.

## Summary

Show, under each applied changeset on the Rollback screen, the SQL that rolling it back would run.
A new `core` port is implemented in `engine` with Liquibase's own SQL generation; the view only
calls a core service.

## Skills (load before building each task)

- Engine/core: `spring-boot` (ignore REST/JPA), `design-patterns`, `code-quality`, `jacoco`.
- App: `reusable-components`, `ui-unit-testing`, `i18n-localization`, `vaadin-aura-design-system`.
- App dev loop: `liquibase-ui-app/.claude/skills/vaadin-devloop/SKILL.md`.

## Impact analysis

**Create**

- Engine adapter for the new port (next to `LiquibaseRollbackAdapter`) and its H2 test.
- A row component for Rollback (keeps `RollbackView` under the 250-line guardrail).

**Modify**

- `core/service/RollbackService.java`: new `RollbackSqlReader` port and a `scopeWithSql` method.
- `app/config`: wire the adapter into `RollbackService`.
- `app/view/rollback/RollbackView.java` and its loader: load SQL in the background, render it.
- `messages_en.properties`: new keys only.
- `RollbackServiceTest`, `RollbackViewTest`.

**Do not touch**

- Gate, fingerprint, redaction rules, execution flow, `PreviewExecutePanel`, other screens,
  `docs/v1`–`docs/v8`.

**New dependencies:** none.

## Tasks

- [x] Task 1: Spike and decision
    - What: on H2, produce per-changeset rollback SQL both ways (TECH §2.2) for count, tag and date
      targets; pick the method whose joined output equals the whole-target preview. Record the choice
      and any cap for large scopes in TECH (Open question 1).
    - Files: scratch only, then `docs/v9/TECH.md`
    - Verify: written comparison in TECH; no production code merged.

- [x] Task 2: Core port and service method
    - What: add `RollbackSqlReader` and `scopeWithSql`; unsupported candidates get no SQL; a reader
      failure for one entry becomes that entry's error.
    - Files: `RollbackService.java`, `RollbackServiceTest.java`
    - Verify: `./mvnw -pl liquibase-ui-core test`.

- [x] Task 3: Engine adapter
    - What: implement the chosen method; redact output; read-only; typed errors through the existing
      classifier.
    - Files: new adapter plus `RollbackSqlAdapterTest.java` (H2)
    - Verify: `./mvnw -pl liquibase-ui-engine -am test` covers AC-V9-1 to AC-V9-4.

- [x] Task 4: Wiring
    - What: register the adapter as the `RollbackSqlReader` in `RollbackService` construction.
    - Files: the existing `app.config` class that builds `RollbackService`
    - Verify: `./mvnw -pl liquibase-ui-app -am test` (context loads).

- [x] Task 5: Rollback view
    - What: row component with `CodeBlock` and copy button; background load; per-row error text;
      i18n keys; existing element ids unchanged.
    - Files: `RollbackView.java`, new row class (`RollbackScopeRow.java`), `RollbackScopeList.java`
      (builds the rows; added 2026-12-16), loader (`RollbackScopeLoader.java`), `messages_en.properties`,
      `RollbackViewTest.java`
    - Verify: `./mvnw -pl liquibase-ui-app -am test` covers AC-V9-5 to AC-V9-7; dev loop `apply`
      exit 0.

- [x] Task 6: Final verification
    - What: full build, then a Rollback screen capture against a seeded scratch instance in light and
      dark, compared with the design artboard; update AC checkboxes in PRD with evidence.
    - Verify: `./mvnw test`; screenshots reviewed.

## Risks

See [TECH.md §4](./TECH.md).
