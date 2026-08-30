# Implementation Plan — docs/v5 (P1)

## Summary

Post-v1 enhancements: wire live Git badges into the mockup project card (FR-16), add dark theme as
CSS token remap (FR-20), and implement remaining P1 features without altering v3 sidebar IA.

## Assumptions

- v4 public release complete; mockup shell stable.
- JGit acceptable as optional `engine` dependency.
- P1 features ship incrementally; order below is suggested priority from mockup impact.

## Implementation steps

- [ ] Task 1: GitStatusPort and JGit adapter
    - What: Read branch and uncommitted count for project root; configurable path scope.
    - Files: `core/port/GitStatusPort.java`, `engine/git/JGitGitStatusAdapter.java`.
    - Verify: Unit tests with temporary Git repo fixtures.

- [ ] Task 2: Live git badges on project card (FR-16)
    - What: Bind branch and uncommitted pills on `SidebarProjectCard` per mockups 1–10.
    - Files: `SidebarProjectCard`, `ProjectStateViewModel`, i18n, CSS badge classes.
    - Verify: TestFX shows `main` + `2 uncommitted` with fixture repo.

- [ ] Task 3: Dirty-tree execution warning (FR-16)
    - What: Confirm dialog before Promote/Data fixes/Rollback when dirty.
    - Files: `ExecutionService` hook or app decorator, Promote/DataFixes/Rollback controllers.
    - Verify: Execute blocked until user acknowledges dialog.

- [ ] Task 4: Dark theme token files (FR-20)
    - What: Split `theme-light.css` / `theme-dark.css`; preference persistence.
    - Files: `app.css` refactor, preferences store, Settings menu toggle.
    - Verify: Theme switch without restart; Overview + Promote DDL readable in dark.

- [ ] Task 5: Theme regression pass
    - What: Walk mockups 1–10 in both themes; fix contrast on status chips.
    - Files: CSS only.
    - Verify: Manual checklist; no layout shifts vs light theme.

- [ ] Task 6: FR-21 liquibase.properties importer
    - What: Dialog maps properties → descriptor; no secrets in YAML.
    - Files: `store` importer, Connections/First launch entry point.
    - Verify: Round-trip import test fixture.

- [ ] Task 7: FR-17 diff / generate-changelog
    - What: Tools entry point; engine facade; preview for generate output.
    - Files: `engine`, new wizard FXML (secondary, not sidebar).
    - Verify: Integration test with Testcontainers.

- [ ] Task 8: FR-19 on-demand drift detection
    - What: Compare connection schema vs changelog expectation; report only.
    - Files: `engine`, results dialog.
    - Verify: Unit test on diff output parsing.

- [ ] Task 9: FR-18 authoring assistant (optional P1)
    - What: Guided changeset wizard writing XML/YAML under project root.
    - Files: `app` wizard FXML.
    - Verify: Generated file validates against changelog parser.

- [ ] Task 10: FR-22 SSH tunnel (optional P1)
    - What: Optional tunnel section on Connections form.
    - Files: `engine` tunnel factory, Connections FXML extension.
    - Verify: Tunnel connect integration test (mock or local).

## Test plan

- [ ] FR-16 badges match mockup project card on all screens
- [ ] FR-16 dirty warning on all three operation executes
- [ ] FR-20 no sidebar IA change; both themes pass chip a11y
- [ ] No P0 regression: promotion gate, vault, audit export

## Open questions

- Uncommitted count: whole repo vs changelog paths only — default?
- Dark theme: follow system preference vs manual toggle only?
