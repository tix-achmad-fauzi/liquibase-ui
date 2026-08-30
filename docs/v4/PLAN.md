# Implementation Plan — docs/v4 (M4)

## Summary

Contradiction flagged before planning: `docs/v4/PRD.md` and `docs/v4/TECH.md` assume v3 shell behavior
is already in place, but the current app code still uses placeholder center content in
`NavigationShell` and does not yet load destination FXML via `FXMLLoader`.
This plan includes a small prerequisite wiring step in `liquibase-ui-app` so v4 First launch and
routing requirements can be implemented correctly without expanding core migration scope.

This feature will deliver v1 shipping readiness for M4: full First launch screen (mockup 10),
empty-state routing, cross-platform installers (`jlink`/`jpackage`), CI release automation,
accessibility/performance gates, and OSS/legal release artifacts.

## Assumptions

- `docs/v4` is the active implementation target, and v4 work may proceed even if some v3 UI internals
  are still scaffold-level.
- Runtime behavior remains desktop-only (`WebApplicationType.NONE`), with no web/server endpoints.
- User-supplied drivers remain external (`~/.liquibase-ui/drivers`), never bundled in installers.
- Existing core/engine/store domain logic is reused; v4 is primarily app-shell + dist + CI + docs
  work.
- CI may not provide all platform runners for real installer execution; where unavailable, manual
  clean-machine evidence is acceptable.
- "Product version string matches shipped release tag" is interpreted as build-time injected version
  (not hardcoded in Java/FXML).

## Impact analysis

### Files to be created (purpose)

- `liquibase-ui-app/src/main/resources/fxml/first-launch-view.fxml` — full mockup-10 onboarding
  layout.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/FxmlViewLoader.java` (or
  equivalent) — Spring-aware FXML + i18n loading.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/service/StartupStateService.java` (or
  equivalent) — empty-state decision + startup scan orchestration.
- `liquibase-ui-app/src/test/java/.../FirstLaunch...Test.java` — UI behavior assertions.
- `liquibase-ui-app/src/test/java/.../NavigationShell...Test.java` — routing/empty-state assertions.
- `.github/workflows/pr.yml`, `.github/workflows/nightly.yml`, `.github/workflows/release.yml` —
  CI pipelines.
- `liquibase-ui-dist/src/main/...` packaging resources (icons, jpackage metadata, scripts) —
  installer inputs.
- `LICENSE`, `NOTICE`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md` — OSS/legal baseline.
- `.github/ISSUE_TEMPLATE/*`, `.github/pull_request_template.md` — contribution templates.
- `docs/v4/RELEASE-QA.md` (or equivalent) — clean-machine/a11y/perf gate checklist.

### Files to be modified (reason)

- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/view/FirstLaunchController.java` — real
  actions (`Open project...`, `Rescan drivers`, copy snippets).
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/NavigationShell.java` —
  destination node rendering + empty-state default routing.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/SidebarProjectCard.java` —
  empty project placeholder behavior.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/PageHeader.java` — logical DB
  selector disabled/default state in empty project mode.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/navigation/NavigationStructure.java` —
  First launch subtitle/copy alignment.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/bootstrap/LiquibaseUiFxApplication.java`
  — startup sequencing and routing hook.
- `liquibase-ui-app/src/main/java/io/github/liquibaseui/app/config/AppRuntimeConfiguration.java` —
  Spring bean wiring for project/artifact services.
- `liquibase-ui-app/src/main/resources/i18n/messages_en.properties` — `firstlaunch.*` and related
  shell keys.
- `liquibase-ui-app/src/main/resources/css/app.css` — mockup-10 card/button/empty-state styles and
  a11y state styles.
- `liquibase-ui-app/pom.xml`, `liquibase-ui-dist/pom.xml`, possibly root `pom.xml` — test/packaging/
  SBOM/quality plugin config.
- `docs/README.md` — current implementation target update to v4 when done.

### Files that must NOT be touched

- `docs/v1/**`, `docs/v2/**`, `docs/v3/**`, `docs/v5/**`, `docs/v6/**` (except cross-link fixes
  only if strictly needed).
- `liquibase-ui-core` migration safety logic (`ExecutionService`, gate logic, domain invariants).
- `liquibase-ui-engine` execution internals unrelated to packaging/startup routing.
- Liquibase tracking table access patterns and security invariants in AGENTS.md.

### New dependencies or packages required

- Test scope (app): `org.testfx:testfx-core`, `org.testfx:testfx-junit5`, headless support (Monocle
  or equivalent per CI OS).
- Build plugins (dist/root): Maven `jlink` + `jpackage` integration plugin(s), SBOM generation plugin
  (e.g., CycloneDX), checksum generation step.
- No new runtime business dependencies expected in `core`/`engine`/`store`.

## Implementation steps

- [x] Task 1: Add view-loading and routing infrastructure for destination screens
    - What: Introduce Spring-aware FXML loading with resource bundle support and render real nodes in
      `NavigationShell` instead of placeholder-only text.
    - Files: `NavigationShell.java`, new loader class (app/navigation or app/view),
      `AppRuntimeConfiguration.java`.
    - Verify: App starts and can render destination content node for First launch without load errors.

- [x] Task 2: Implement full First launch screen (mockup 10) and controller wiring
    - What: Replace stub with icon/heading/copy, three numbered cards, copyable snippets,
      primary/secondary actions.
    - Files: `first-launch-view.fxml` (new), `first-launch-stub-view.fxml` (retire/replace),
      `FirstLaunchController.java`, `messages_en.properties`, `app.css`.
    - Verify: Screen matches required copy/actions; copy buttons place expected text in clipboard.

- [x] Task 3: Implement startup empty-state detection and route transitions
    - What: Evaluate project-open/driver state at startup (non-blocking scan), default to First launch
      when required, route to Overview after project open.
    - Files: `LiquibaseUiFxApplication.java`, `NavigationShell.java`, new startup/orchestration
      service, `AppRuntimeConfiguration.java`.
    - Verify: Clean profile launches to First launch; opening a project transitions center content to
      Overview.

- [x] Task 4: Integrate Open project chooser and driver rescan behavior
    - What: Add file chooser flow for project root and connect `Rescan drivers` to artifact registry
      refresh.
    - Files: `FirstLaunchController.java`, startup/service wiring classes, optionally
      `DriverInventoryController.java` for shared refresh behavior.
    - Verify: Open project action updates state and routing; rescan reflects driver presence change.

- [x] Task 5: Align sidebar empty state and logical DB selector behavior
    - What: Show "No project open" placeholder card, hide git badges/path details as needed, disable
      or default logical DB selector in empty state.
    - Files: `SidebarProjectCard.java`, `PageHeader.java`, `NavigationShell.java`,
      `messages_en.properties`, `app.css`.
    - Verify: Sidebar chrome remains visible; empty-state project card and logical-db behavior match
      FR-UI-04.

- [x] Task 6: Apply accessibility and keyboard-operability gates in app shell
    - What: Ensure tab order, Enter activation, focus trap/restore for chooser/dialog paths, and
      chip/badge semantics not color-only.
    - Files: relevant app navigation/view controllers, `app.css`, app tests.
    - Verify: Keyboard-only traversal passes checklist across First launch and sidebar navigation.

- [x] Task 7: Build dist module for native packaging
    - What: Configure `liquibase-ui-dist` for `jlink` runtime image and platform-specific `jpackage`
      profiles (win/mac x64/mac arm64/linux), including metadata/icons and legal files.
    - Files: `liquibase-ui-dist/pom.xml`, new dist resource/config files.
    - Verify: Installer artifact can be produced from dist module for at least one platform locally.

- [x] Task 8: Add CI pipelines for PR/nightly/tagged release
    - What: Implement PR quality pipeline, nightly matrix, and tagged release pipeline with artifacts,
      checksums, SBOM, and signing/notarization hooks.
    - Files: `.github/workflows/*.yml`, helper scripts if needed.
    - Verify: Workflow definitions validate and release job structure produces expected artifact set in
      dry-run/tag test.

- [x] Task 9: Add packaging smoke tests and performance gates
    - What: Add automated/manual smoke path for clean machine flow (install → First launch → driver
      → project → migration) plus cold-start and matrix interaction thresholds.
    - Files: app tests, smoke scripts/docs, `docs/v4/RELEASE-QA.md`.
    - Verify: Evidence captured for ≤5s startup target and ≤10min first migration path.

- [x] Task 10: Add OSS/legal/community artifacts and finalize docs index
    - What: Add Apache 2.0 license bundle files, contribution templates, trademark disclaimer
      placement, and docs index target updates.
    - Files: `LICENSE`, `NOTICE`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`,
      `.github/ISSUE_TEMPLATE/*`, `.github/pull_request_template.md`, `docs/README.md`.
    - Verify: Release checklist confirms required docs present and disclaimer appears in distribution
      docs/about surface.

## Edge cases and risks

- Spec/codebase baseline mismatch: v4 assumes mature shell; current shell still scaffolded.
  Handling: Explicit prerequisite wiring in Task 1 before feature implementation.

- Ambiguous empty-state rule in TECH 1.1 (`no project open OR (drivers empty AND no project)`):
  logically collapses to `no project open`.
  Handling: Confirm intended behavior for "project open but no drivers" in open questions.

- FX thread blocking risk during scan/open operations: file I/O and scanning can freeze UI.
  Handling: Keep scan/open in background executor; UI updates via FX thread only.

- Cross-platform packaging divergence: `jpackage` flags and signing differ by OS/arch.
  Handling: profile-per-target config + matrix-specific scripts + credential-gated signing steps.

- Headless UI test flakiness: chooser/focus tests can be unstable in CI.
  Handling: isolate deterministic TestFX checks, keep clean-machine smoke checklist for final release
  gating.

- Legal compliance drift: missing NOTICE/disclaimer in installer payloads.
  Handling: enforce artifact inclusion in dist config and release workflow checks.

## Test plan

- [ ] AC1: Native installers produced via `jpackage` with a bundled JRE — no separate Java install
  required
    - Tested in: Task 7
    - How: Build installers from dist profiles and verify runtime is bundled on generated artifacts.

- [ ] AC2: Builds are produced by CI from a tagged commit
    - Tested in: Task 8
    - How: Run tagged release workflow and confirm artifacts originate from tag-triggered pipeline.

- [ ] AC3: Application starts with no drivers present and guides the user from that state
    - Tested in: Task 3, Task 4
    - How: Clean-profile startup with empty drivers directory; verify First launch guidance is shown.

- [ ] AC4: Default center content when no project is open and/or no drivers are detected routes to
  First launch (not a blank placeholder).
    - Tested in: Task 1, Task 3
    - How: Startup routing assertions and UI test for rendered First launch view.

- [ ] AC5: Page title: "First launch" with subtitle "no drivers, no project — the state every new
  user starts in."
    - Tested in: Task 2
    - How: UI assertion for exact title/subtitle text from resource bundle.

- [ ] AC6: Centered empty-state: icon, heading "No drivers, no project yet", explanatory copy about
  user-supplied drivers.
    - Tested in: Task 2
    - How: UI structure/style assertions against FXML nodes and copy.

- [ ] AC7: Copy a JDBC driver into `~/.liquibase-ui/drivers` — with copyable Maven coordinate snippet
  (e.g. `org.postgresql:postgresql:42.7.3`).
    - Tested in: Task 2
    - How: Click copy action and validate clipboard content.

- [ ] AC8: Open a Git repository as a project — with copyable path example.
    - Tested in: Task 2, Task 4
    - How: Validate copy action and project chooser flow from First launch.

- [ ] AC9: Define environments and a connection — with rank ordering example (`dev → staging →
  production`).
    - Tested in: Task 2
    - How: UI copy verification for step-3 instructional text.

- [ ] AC10: Primary action: **Open project...** (file chooser).
    - Tested in: Task 4
    - How: Trigger button, assert chooser flow/state update, and route transition behavior.

- [ ] AC11: Secondary action: **Rescan drivers**.
    - Tested in: Task 4
    - How: Trigger action and assert artifact registry refresh result reflected in UI state.

- [ ] AC12: Sidebar still visible with mockup shell chrome; project card shows empty or placeholder
  state.
    - Tested in: Task 5
    - How: UI assertions for sidebar presence, branding, and placeholder project card fields.

- [ ] AC13: Logical database pill present but disabled or shows default when no project loaded.
    - Tested in: Task 5
    - How: Verify selector visibility plus disabled/default behavior in empty state.

- [ ] AC14: Sidebar subtitle "Unofficial community UI" visible on every screen including First
  launch.
    - Tested in: Task 5
    - How: Navigation sweep assertions for subtitle presence.

- [ ] AC15: Product version string matches shipped release tag.
    - Tested in: Task 7, Task 8
    - How: Validate build/version injection in app metadata and packaged artifact metadata.

- [ ] AC16: Trademark disclaimer in distribution docs and About dialog — not endorsed by Liquibase
  Inc.
    - Tested in: Task 10
    - How: Check NOTICE/docs/about surface for exact disclaimer language.

- [ ] AC17: All primary flows keyboard-operable through mockup sidebar and page actions.
    - Tested in: Task 6, Task 9
    - How: Keyboard-only traversal checklist + focused UI tests.

- [ ] AC18: Every status chip and badge uses icon + label + color (not color alone).
    - Tested in: Task 6
    - How: Visual/a11y assertions for label/icon presence on chip/badge controls.

## Open questions

- Should "default to First launch" apply only when no project is open, or also when a project is open
  but drivers are empty? (TECH 1.1 expression is ambiguous.)
- There is currently no About dialog entry point in the shell; should v4 add one, or is installer/docs
  disclaimer sufficient for M4?
- For macOS notarization/signing, should v4 block release when credentials are missing, or allow
  unsigned artifacts with a release note warning?
- For CI on macOS arm64 and Windows installer smoke, should automation be mandatory, or is documented
  manual clean-machine evidence acceptable for first public release?
