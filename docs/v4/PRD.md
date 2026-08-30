# Product Requirements Document — liquibase-ui (v4 / M4)

| Field              | Value                                       |
|--------------------|---------------------------------------------|
| **Version**        | docs/v4 — M4 packaging and public release   |
| **Builds on**      | [docs/v3](../v3/) — complete P0 feature set |
| **Last updated**   | 2026-08-30                                  |
| **Technical spec** | [TECH.md](./TECH.md)                        |
| **Visual spec**    | [docs/mockups/](../mockups/)                |

### Scope (this version)

1. **First launch onboarding** — full empty-state screen
   per [10.firstlaunch.png](../mockups/10.firstlaunch.png).
2. Cross-platform native installers, CI release pipeline, contribution/legal artifacts, success
   metrics as shipping gates, full product v1 NFR compliance including **visual and accessibility**
   gates against the mockup shell.

### Inherited constraints

Complete P0 from v1–v3. This milestone adds distribution and project OSS hygiene — no new migration
features. UI MUST remain aligned with the v3 mockup shell; First launch replaces the v3 nav stub.

---

## 1. Goals (shipping)

| #  | Goal                                                     | How we know it succeeded                                        |
|----|----------------------------------------------------------|-----------------------------------------------------------------|
| G5 | Reduce time to first successful migration for a new user | New user on clean machine completes first migration in ≤ 10 min |

G1–G4 delivered in v2–v3. G5 is measured through the First launch → Drivers → Open project →
Connections flow (mockups 10, 8, 6).

---

## 2. Functional Requirements

### FR-15 — Cross-platform distribution

Ship runnable builds for Windows, macOS (Intel and Apple Silicon), and Linux.

- [ ] Native installers produced via `jpackage` with a bundled JRE — no separate Java install
  required
- [ ] Builds are produced by CI from a tagged commit
- [ ] Application starts with no drivers present and guides the user from that state

### FR-UI-04 — First launch (mockup 10)

Replace the v3 First launch stub with the full onboarding screen.

- [ ] Default center content when no project is open and/or no drivers are detected routes to First
  launch (not a blank placeholder).
- [ ] Page title: "First launch" with subtitle "no drivers, no project — the state every new user
  starts in."
- [ ] Centered empty-state: icon, heading "No drivers, no project yet", explanatory copy about
  user-supplied drivers.
- [ ] Three numbered steps in bordered cards:
    1. Copy a JDBC driver into `~/.liquibase-ui/drivers` — with copyable Maven coordinate snippet
       (e.g. `org.postgresql:postgresql:42.7.3`).
    2. Open a Git repository as a project — with copyable path example.
    3. Define environments and a connection — with rank ordering example (`dev → staging →
     production`).
- [ ] Primary action: **Open project...** (file chooser).
- [ ] Secondary action: **Rescan drivers**.
- [ ] Sidebar still visible with mockup shell chrome; project card shows empty or placeholder state.
- [ ] Logical database pill present but disabled or shows default when no project loaded.

### FR-UI-05 — Shipping visual and branding gates

- [ ] Sidebar subtitle "Unofficial community UI" visible on every screen including First launch.
- [ ] Product version string matches shipped release tag.
- [ ] Trademark disclaimer in distribution docs and About dialog — not endorsed by Liquibase Inc.
- [ ] All primary flows keyboard-operable through mockup sidebar and page actions.
- [ ] Every status chip and badge uses icon + label + color (not color alone).

---

## 3. Non-Functional Requirements (shipping gates)

| Area                | Requirement                                                                                          |
|---------------------|------------------------------------------------------------------------------------------------------|
| **Portability**     | Identical behavior across Windows, macOS, and Linux; path handling must not assume a separator       |
| **Accessibility**   | Keyboard navigation for all primary flows; state never by color alone; focus trap/restore on dialogs |
| **Visual fidelity** | First launch and shell match mockups 10 and sidebar pattern on mockups 1–9                           |
| **i18n**            | UI strings externalized; English is v1 shipping locale                                               |
| **Privacy**         | No telemetry in v1. If added later, opt-in only and documented                                       |
| **Performance**     | Cold start ≤ 5 s to First launch or Overview; matrix interaction without visible freeze > 100 ms     |

---

## 4. Licensing and Open Source Considerations

- Proposed project license: **Apache 2.0**, matching Liquibase OSS.
- **Drivers are deliberately not bundled** (licensing and compatibility — see v1 PRD NG7). First
  launch step 1 MUST explain this (mockup copy).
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

The ≤ 10 min metric is validated via clean-machine smoke using the First launch UI path.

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

FR-15, FR-UI-04, FR-UI-05, documentation, CI-built installers for three platforms, contribution
guidelines, first tagged release.

*Exit criteria: a new user on a clean machine installs, sees First launch (mockup 10), adds a
driver, opens a project, and completes their first migration in under 10 minutes.*

Implementation tasks: [PLAN.md](./PLAN.md).

---

## 7. Risks

| Risk                                  | Mitigation                                                          |
|---------------------------------------|---------------------------------------------------------------------|
| Single-maintainer bus factor          | Clear architecture docs and `good-first-issue` backlog from day one |
| First launch bypassed by dev defaults | Packaging smoke asserts empty-state routing on clean profile        |

Post-v1: P1 backlog in [v5](../v5/), prioritized by community issues.
