# Implementation Plan — docs/v4 (M4)

## Summary

Ship public v1: replace First launch stub with mockup 10, add empty-state routing, native
installers,
CI release pipeline, and visual/a11y shipping gates on the v3 mockup shell.

## Assumptions

- v3 mockup shell and screens 1–9 are complete before v4 packaging work starts.
- Clean-machine smoke runs on all four target platforms (Win, macOS x64/arm64, Linux).
- No new migration features in M4.

## Impact analysis

### Files to be created

- `liquibase-ui-app/src/main/resources/fxml/first-launch-view.fxml` — replaces stub.
- `liquibase-ui-dist/` jpackage config profiles per OS/arch.
- CI workflow files for PR, nightly, and tagged release pipelines.
- `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, issue/PR templates (if not present).
- Packaging smoke test scripts or TestFX clean-profile test.
- Release QA checklist referencing mockups 1–10.

### Files to be modified

- `FirstLaunchController.java` — full onboarding actions.
- `NavigationShell.java` — empty-state default routing to First launch.
- `messages_en.properties` — `firstlaunch.*` keys from mockup 10.
- `app.css` — step card styling for First launch.
- `docs/README.md` — current implementation target → v4 ship.
- About dialog / app metadata — version + unofficial disclaimer.

### Files that must NOT be touched

- `docs/v1/**`, `docs/v2/**` — frozen.
- Core promotion/audit logic unless regression fix required.

## Implementation steps

- [ ] Task 1: First launch FXML (mockup 10)
    - What: Three step cards, copyable snippets, Open project + Rescan drivers buttons.
    - Files: `first-launch-view.fxml`, `FirstLaunchController.java`, i18n, CSS.
    - Verify: TestFX loads screen; Copy buttons work; matches mockup layout.

- [ ] Task 2: Empty-state routing
    - What: Default to First launch when no project/drivers; transition to Overview on project open.
    - Files: `NavigationShell.java`, bootstrap startup sequence.
    - Verify: Clean user profile shows First launch on launch.

- [ ] Task 3: Sidebar empty-state project card
    - What: Placeholder when no project; shell chrome unchanged.
    - Files: `SidebarProjectCard`, i18n.
    - Verify: First launch shows sidebar with brand + nav groups.

- [ ] Task 4: About dialog and branding
    - What: Version string, "Unofficial community UI", trademark disclaimer.
    - Files: app metadata, optional About FXML.
    - Verify: Disclaimer text matches PRD §4.

- [ ] Task 5: Accessibility pass on v3 shell
    - What: Tab order, keyboard nav, focus trap on dialogs, chip accessible text audit.
    - Files: controllers, `StatusChip`, QA checklist.
    - Verify: Manual a11y checklist signed off for mockups 1–10 flows.

- [ ] Task 6: liquibase-ui-dist and jpackage profiles
    - What: jlink image, per-OS installers, icons, LICENSE/NOTICE bundling.
    - Files: `liquibase-ui-dist/pom.xml`, platform configs.
    - Verify: Local installer build succeeds on at least one OS.

- [ ] Task 7: CI release pipeline
    - What: PR checks, nightly matrix, tagged release with SBOM + checksums + signing hooks.
    - Files: CI workflows, release docs.
    - Verify: Dry-run release produces artifacts.

- [ ] Task 8: Packaging smoke tests
    - What: Clean-machine path: install → First launch → driver → project → migration ≤ 10 min.
    - Files: smoke scripts, sample project fixture.
    - Verify: Passes on all target platforms (documented manual if CI runners limited).

- [ ] Task 9: Performance gates
    - What: Cold start ≤ 5 s; matrix 500+ rows ≤ 100 ms interaction freeze.
    - Files: perf test or manual benchmark doc.
    - Verify: Metrics recorded in release QA.

- [ ] Task 10: OSS hygiene and docs index
    - What: LICENSE, NOTICE, CONTRIBUTING, templates; update docs/README implementation target.
    - Files: repo root docs, `docs/README.md`.
    - Verify: First public commit checklist complete.

## Test plan

- [ ] AC FR-UI-04: First launch content, steps, actions, routing
    - Tested in: Task 1, Task 2
    - How: TestFX + clean-profile manual smoke.

- [ ] AC FR-15: Native installers, CI tagged build, no-driver launch guidance
    - Tested in: Task 6, Task 7, Task 8
    - How: Per-platform install smoke.

- [ ] AC FR-UI-05: Branding, keyboard nav, icon+label states
    - Tested in: Task 4, Task 5
    - How: QA checklist + TestFX focus tests.

- [ ] AC G5: ≤ 10 min first migration on clean machine
    - Tested in: Task 8
    - How: Timed packaging smoke.

## Open questions

- macOS notarization credentials available for first public tag?
- Sample project bundled in installer vs downloaded separately?
