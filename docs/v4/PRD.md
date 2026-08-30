# Product Requirements Document — liquibase-ui (v4 / M4)

| Field              | Value                                       |
|--------------------|---------------------------------------------|
| **Version**        | docs/v4 — M4 packaging and public release   |
| **Builds on**      | [docs/v3](../v3/) — complete P0 feature set |
| **Last updated**   | 2026-08-30                                  |
| **Technical spec** | [TECH.md](./TECH.md)                        |

### Scope (this version)

Cross-platform native installers, CI release pipeline, contribution/legal artifacts, success metrics
as shipping gates, full product v1 NFR compliance.

### Inherited constraints

Complete P0 from v1–v3. This milestone adds distribution and project OSS hygiene — no new migration
features.

---

## 1. Goals (shipping)

| #  | Goal                                                     | How we know it succeeded                                        |
|----|----------------------------------------------------------|-----------------------------------------------------------------|
| G5 | Reduce time to first successful migration for a new user | New user on clean machine completes first migration in ≤ 10 min |

G1–G4 delivered in v2–v3.

---

## 2. Functional Requirements

### FR-15 — Cross-platform distribution

Ship runnable builds for Windows, macOS (Intel and Apple Silicon), and Linux.

- [ ] Native installers produced via `jpackage` with a bundled JRE — no separate Java install
  required
- [ ] Builds are produced by CI from a tagged commit
- [ ] Application starts with no drivers present and guides the user from that state

---

## 3. Non-Functional Requirements (shipping gates)

| Area              | Requirement                                                                                    |
|-------------------|------------------------------------------------------------------------------------------------|
| **Portability**   | Identical behavior across Windows, macOS, and Linux; path handling must not assume a separator |
| **Accessibility** | Keyboard navigation for all primary flows; state never by color alone                          |
| **i18n**          | UI strings externalized; English is v1 shipping locale                                         |
| **Privacy**       | No telemetry in v1. If added later, opt-in only and documented                                 |
| **Performance**   | Cold start ≤ 5 s; matrix interaction without visible freeze > 100 ms (see TECH)                |

---

## 4. Licensing and Open Source Considerations

- Proposed project license: **Apache 2.0**, matching Liquibase OSS.
- **Drivers are deliberately not bundled** (licensing and compatibility — see v1 PRD NG7).
- JavaFX (OpenJFX) is GPLv2 with Classpath Exception; bundling via `jpackage` needs licensing note
  in distribution `NOTICE`.
- The repository ships `LICENSE`, `NOTICE`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, and issue/PR
  templates from the first public commit.
- The Liquibase name and logo are trademarks of Liquibase Inc. The project must state clearly that
  it is an unofficial, community-built UI and must not imply endorsement.

---

## 5. Success Metrics

### Leading indicators (first 4–8 weeks after public release)

| Metric                                                      | Target              | Stretch |
|-------------------------------------------------------------|---------------------|---------|
| Time to first successful `update` for a new user            | ≤ 10 min            | ≤ 5 min |
| Setup completion rate (launch → first connection tested OK) | ≥ 70%               | ≥ 85%   |
| Releases downloaded                                         | 500 in first month  | 2,000   |
| Distinct external issue reporters                           | ≥ 20 in first month | ≥ 50    |
| Crash-free execution rate                                   | ≥ 95% of operations | ≥ 99%   |

### Lagging indicators (3–6 months)

| Metric                                                       | Target                             |
|--------------------------------------------------------------|------------------------------------|
| External contributors with a merged PR                       | ≥ 10                               |
| Reported incidents attributable to an ungated DDL deployment | 0                                  |
| Median time to first maintainer response on issues           | ≤ 72 h                             |
| Community-contributed driver compatibility reports           | ≥ 15 distinct engine/version pairs |

---

## 6. Timeline and Exit Criteria

**M4 — Packaging and public release (3 weeks)**

FR-15, documentation, CI-built installers for three platforms, contribution guidelines, first tagged
release.

*Exit criteria: a new user on a clean machine installs and completes their first migration in under
10 minutes.*

---

## 7. Risks

| Risk                         | Mitigation                                                          |
|------------------------------|---------------------------------------------------------------------|
| Single-maintainer bus factor | Clear architecture docs and `good-first-issue` backlog from day one |

Post-v1: P1 backlog in [v5](../v5/), prioritized by community issues.
