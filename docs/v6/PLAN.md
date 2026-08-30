# Implementation Plan — docs/v6 (P2)

## Summary

Architecture guardrails only — no delivery timeline. Ensures P2 features extend the v3 mockup shell
and do not introduce a parallel desktop navigation model.

## Principles

1. One shell: `NavigationShell` + sidebar groups from mockups.
2. Capabilities drive UI — engines and rollback methods hide/show controls, not new layouts.
3. New persistent screens need mockup PNGs before implementation.
4. CLI (FR-24) shares core services; zero JavaFX in `core`.

## Guardrail tasks (apply when P2 work starts)

- [ ] Task G1: NavDestination registry
    - What: Formalize sidebar registration API; migrate hardcoded v3 nav items to registry entries.
    - Verify: Architecture test — all destinations registered with `group` + i18n key.

- [ ] Task G2: Mockup gate in PR template
    - What: PR checklist item — "UI change has mockup PNG or ADR exception."
    - Verify: CONTRIBUTING.md updated.

- [ ] Task G3: Architecture tests
    - What: `core` → no JavaFX; `app` controllers → no engine enum switches; single
      `NavigationShell`.
    - Verify: ArchUnit in CI.

- [ ] Task G4: FR-23 adapter template
    - What: Document new engine checklist — adapter, capabilities, Connections form fragment, driver
      row, mockup 6 screenshot update.
    - Verify: ADR template in docs/adr.

- [ ] Task G5: FR-24 CLI module skeleton
    - What: `liquibase-ui-cli` depends on core/engine/store only; subcommand stubs.
    - Verify: `./mvnw -pl liquibase-ui-cli test` passes; no JavaFX on classpath.

- [ ] Task G6: FR-26 ApprovalPolicy port
    - What: No-op default; Promote DDL UI hook point documented in TECH.
    - Verify: Unit test — default policy allows execution unchanged.

## Open questions (resolve per FR in ADR)

- FR-25 shared audit: H2 replacement backend vs remote API?
- FR-26 approval: in-app only vs external ticket system webhook?
- FR-27 SPI versioning aligned with Liquibase extension semver?
