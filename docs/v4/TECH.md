# Technical Specification — liquibase-ui (v4 / M4)

| Field       | Value                                                            |
|-------------|------------------------------------------------------------------|
| Version     | docs/v4 — M4 packaging and public release                        |
| Builds on   | [docs/v3/TECH.md](../v3/TECH.md)                                 |
| Source PRD  | [PRD.md](./PRD.md)                                               |
| Visual spec | [docs/mockups/10.firstlaunch.png](../mockups/10.firstlaunch.png) |

### Scope

1. **First launch full screen** — replace v3 stub; empty-state routing.
2. `liquibase-ui-dist`, jlink/jpackage, CI release matrix, SBOM/checksums/signing, packaging smoke
   tests, accessibility/performance release gates, definition of done for product v1.

---

## 1. First launch routing and UI

### 1.1 Empty-state detection

On application start, after artifact scan kickoff (non-blocking):

```text
if no project open OR (drivers empty AND no project):
    defaultDestination = FIRST_LAUNCH
else if project open:
    defaultDestination = OVERVIEW
```

User may always navigate to First launch from Setup nav. Opening a project from First launch
transitions default center to Overview.

### 1.2 FXML

Replace `first-launch-stub-view.fxml` with `first-launch-view.fxml`:

- Centered `VBox` with icon, heading, description (mockup 10 copy).
- Three step cards (`HBox` or `VBox` with numbered badges 1–3).
- Each step card contains copyable `TextField` or `Label` + Copy button for coordinate/path
  examples.
- Bottom `HBox`: `Open project...` (primary), `Rescan drivers` (secondary outline).

Wire `FirstLaunchController`:

- `openProjectAction` → existing project open flow (`ProjectService`).
- `rescanDriversAction` → artifact registry refresh; if drivers appear, update step 1 visual state
  (optional checkmark — not required for v4 AC).

### 1.3 Sidebar in empty state

Project card shows placeholder:

- Title: "No project open" (i18n).
- Path: em dash or hidden.
- Git badges hidden.

Vault footer still reflects real vault state (user may need to unlock before saving credentials).

### 1.4 Clean-machine path (G5)

Documented smoke sequence for packaging validation:

1. Install from native installer (no Java, no drivers).
2. Launch → First launch visible within 5 s.
3. Rescan drivers (empty) → copy coordinate from step 1.
4. User adds JAR externally → Rescan → driver appears on Drivers screen.
5. Open project → Overview or Connections prompt.
6. Test connection → Promote or rank-1 update with preview → first migration.

Target: ≤ 10 minutes wall clock on reference hardware.

---

## 2. liquibase-ui-dist module

Responsibilities:

- Runtime image generation with `jlink`.
- Platform-specific `jpackage` configuration.
- Icons, installer metadata, license/NOTICE inclusion, signing hooks.
- Build profiles: Windows x64, macOS x64, macOS arm64, Linux x64.
- About dialog text: unofficial community UI disclaimer.

No business logic in `dist`.

---

## 3. Build and reproducibility

Parent POM (extends v1):

- Maven Wrapper committed.
- No dynamic dependency version ranges.
- Reproducible build settings; deterministic archive ordering where supported.
- Release artifacts: SHA-256 checksums + SBOM.
- Dependency vulnerability and license checks in CI.

JPMS: classpath acceptable for v1; strict JPMS deferred (ADR-006).

---

## 4. CI/CD and release

### 4.1 Pull request pipeline

1. Formatting and license headers.
2. Compile all modules on Java 25.
3. Unit and architecture tests.
4. Integration tests on Linux.
5. Static analysis, dependency convergence, vulnerability, license checks.
6. Test and coverage reports.
7. TestFX smoke: First launch renders; sidebar nav keyboard focus.

### 4.2 Main/nightly pipeline

- Full database/version compatibility matrix.
- JavaFX UI smoke tests including First launch empty state.
- Installer build smoke tests.
- Performance regression scenarios.

### 4.3 Tagged release pipeline

OS/arch matrix: Windows x64, macOS x64, macOS arm64, Linux x64.

Each job: native installer + bundled runtime, `LICENSE`/`NOTICE`, SHA-256 + SBOM, signing/
notarization when credentials configured.

**No JDBC drivers or MongoDB extension JARs packaged.**

Release notes MUST state unofficial community project — not endorsed by Liquibase Inc.

---

## 5. Packaging smoke tests

Per target OS:

- Install/uninstall.
- Launch with no Java and no drivers → **assert First launch screen (mockup 10)**.
- Copy snippet from step 1; add user-supplied test driver; Rescan.
- Open sample project.
- Test connection and perform preview + migration.

Clean-machine test: first migration in under 10 minutes.

Screenshot or TestFX capture optional artifact for release QA checklist.

---

## 6. Performance release gates

| Scenario                               | Target                          |
|----------------------------------------|---------------------------------|
| Cold start to First launch or Overview | ≤ 5 s                           |
| Matrix interaction, 500+ rows          | No visible freeze > 100 ms      |
| Status refresh, 1,000 changesets       | ≤ 3 s excluding network latency |

---

## 7. Accessibility release gate

Visual + behavioral checks against mockup shell:

- Tab order: sidebar nav → page header actions → page body → primary buttons.
- All nav items reachable by keyboard; Enter activates selection.
- Status chips expose accessible text (not `-fx-background-color` alone).
- Dialog focus trap/restore on Open project chooser and vault unlock.
- High-contrast: status chips remain readable (icon + label mandatory).

Manual checklist documented in release QA template referencing mockups 1–10.

---

## 8. Coverage and quality gates

- `core`: ≥ 90% line, ≥ 85% branch.
- Overall: ≥ 80% line, ≥ 70% branch.
- Zero known critical/high vulnerabilities in shipped runtime unless ADR + mitigation.
- Static analysis: no blocker/critical findings.

Full requirements traceability (FR-01–FR-15, FR-UI-04, FR-UI-05).

---

## 9. Definition of Done for product v1

v1 is technically complete only when:

- All P0 acceptance criteria in v1–v4 PRDs have automated or documented manual verification.
- Mockup screens 1–10 implemented and visually aligned (v3: 1–9; v4: 10).
- Promotion gate has no known bypass through UI or use-case layer.
- Preview-to-execution staleness enforced in process, not UI-only.
- DDL and DML histories and locks demonstrably separate.
- Supported engines pass published compatibility matrix.
- Secrets absent from descriptor, logs, audit exports, crash reports, test snapshots.
- All database/Liquibase work off JavaFX Application Thread.
- Installers pass clean-machine smoke on all target platforms including First launch.
- License, NOTICE, trademark disclaimer, SBOM, checksums, contribution files ship.
- Blocking open decisions resolved in ADRs under [docs/adr/](../adr/).

---

## 10. M4 exit criteria

New user on each target platform installs without Java, sees First launch, adds a driver, opens a
project, and completes first migration in under 10 minutes. Documentation index at
[docs/README.md](../README.md) current.

Follow-up ADR: ADR-006 (JPMS/classpath strategy for packaged runtime).

Implementation tasks: [PLAN.md](./PLAN.md).
