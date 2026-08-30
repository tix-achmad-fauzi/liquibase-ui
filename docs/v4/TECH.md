# Technical Specification — liquibase-ui (v4 / M4)

| Field      | Value                                     |
|------------|-------------------------------------------|
| Version    | docs/v4 — M4 packaging and public release |
| Builds on  | [docs/v3/TECH.md](../v3/TECH.md)          |
| Source PRD | [PRD.md](./PRD.md)                        |

### Scope

`liquibase-ui-dist`, jlink/jpackage, CI release matrix, SBOM/checksums/signing, packaging smoke
tests, accessibility/performance release gates, definition of done for product v1.

---

## 1. liquibase-ui-dist module

Responsibilities:

- Runtime image generation with `jlink`.
- Platform-specific `jpackage` configuration.
- Icons, installer metadata, license/NOTICE inclusion, signing hooks.
- Build profiles: Windows x64, macOS x64, macOS arm64, Linux x64.

No business logic in `dist`.

---

## 2. Build and reproducibility

Parent POM (extends v1):

- Maven Wrapper committed.
- No dynamic dependency version ranges.
- Reproducible build settings; deterministic archive ordering where supported.
- Release artifacts: SHA-256 checksums + SBOM.
- Dependency vulnerability and license checks in CI.

JPMS: classpath acceptable for v1; strict JPMS deferred (ADR-006).

---

## 3. CI/CD and release

### 3.1 Pull request pipeline

1. Formatting and license headers.
2. Compile all modules on Java 25.
3. Unit and architecture tests.
4. Integration tests on Linux.
5. Static analysis, dependency convergence, vulnerability, license checks.
6. Test and coverage reports.

### 3.2 Main/nightly pipeline

- Full database/version compatibility matrix.
- JavaFX UI smoke tests.
- Installer build smoke tests.
- Performance regression scenarios.

### 3.3 Tagged release pipeline

OS/arch matrix: Windows x64, macOS x64, macOS arm64, Linux x64.

Each job: native installer + bundled runtime, `LICENSE`/`NOTICE`, SHA-256 + SBOM, signing/
notarization when credentials configured.

**No JDBC drivers or MongoDB extension JARs packaged.**

Release notes MUST state unofficial community project — not endorsed by Liquibase Inc.

---

## 4. Packaging smoke tests

Per target OS:

- Install/uninstall.
- Launch with no Java and no drivers.
- Open sample project.
- Add user-supplied test driver.
- Test connection and perform preview + migration.

Clean-machine test: first migration in under 10 minutes.

---

## 5. Performance release gates

| Scenario                          | Target                          |
|-----------------------------------|---------------------------------|
| Cold start to usable start screen | ≤ 5 s                           |
| Matrix interaction, 500+ rows     | No visible freeze > 100 ms      |
| Status refresh, 1,000 changesets  | ≤ 3 s excluding network latency |

---

## 6. Accessibility release gate

- Primary flows fully keyboard operable.
- Accessible text on controls; dialog focus trap/restore.
- State icons include text alternatives.

---

## 7. Coverage and quality gates

- `core`: ≥ 90% line, ≥ 85% branch.
- Overall: ≥ 80% line, ≥ 70% branch.
- Zero known critical/high vulnerabilities in shipped runtime unless ADR + mitigation.
- Static analysis: no blocker/critical findings.

Full requirements traceability (all FR-01–FR-15) — see consolidated table in original spec; v4
verifies FR-15 via per-platform clean-machine smoke.

---

## 8. Definition of Done for product v1

v1 is technically complete only when:

- All P0 acceptance criteria in v1–v4 PRDs have automated or documented manual verification.
- Promotion gate has no known bypass through UI or use-case layer.
- Preview-to-execution staleness enforced in process, not UI-only.
- DDL and DML histories and locks demonstrably separate.
- Supported engines pass published compatibility matrix.
- Secrets absent from descriptor, logs, audit exports, crash reports, test snapshots.
- All database/Liquibase work off JavaFX Application Thread.
- Installers pass clean-machine smoke on all target platforms.
- License, NOTICE, trademark disclaimer, SBOM, checksums, contribution files ship.
- Blocking open decisions resolved in ADRs under [docs/adr/](../adr/).

---

## 9. M4 exit criteria

New user on each target platform installs without Java, adds a driver, completes first migration in
under 10 minutes. Documentation index at [docs/README.md](../README.md) current.

Follow-up ADR: ADR-006 (JPMS/classpath strategy for packaged runtime).
