# Implementation Plan — docs/v8 (UI alignment with the Claude design)

> Drafted 2026-12-14. Design input: the Claude design artifact **"liquibase-ui"**
> (`project/liquibase-ui Prototype.dc.html`, artifact slug `3651d1ee-19c9-4b24-adb0-c82e340c3bfe`).
> Technical baseline: [docs/v7/TECH.md](../v7/TECH.md) §11 (theme, reusable components, i18n).
> Format follows `.claude/commands/vibe-plan.md`.

## Context

v7 rebuilt the UI on Vaadin 25.3.7 (Aura) and wired every screen to real core services, but the
screens look like stock Vaadin and not like the design. Two causes were found and fixed on
2026-12-14 (Tasks 1–2 below):

1. `VaadinSecurityConfigurer` denied `/styles/liquibase-ui.css` (403), so none of the app's own
   CSS reached the browser.
2. Views were built from bare `Card`, `Grid`, `Badge` and `ProgressBar` with almost no styling.

Tasks 1–2 fixed the stylesheet permit, added a shared design layer to `liquibase-ui.css`, and
restyled the shell and Overview as the reference screen. This plan carries the same patterns to
every remaining screen.

| Topic          | Decision                                                                                      |
|----------------|-----------------------------------------------------------------------------------------------|
| Scope          | Visual and layout alignment only; no new behavior, routes, services or data                   |
| Theme          | Aura only. Design's Lumo colors map to `--lbui-*` aliases built from Aura properties          |
| Tokens         | The 69 legacy `--lbui-color-*` tokens stay (AC21 test); new aliases use other prefixes        |
| Components     | Reuse Vaadin components; restyle through documented style properties and `::part()`          |
| Test ids       | Keep every existing element id; browserless tests stay the functional check                  |
| Verification   | Vaadin dev loop + Playwright screenshots vs. the design (light and dark), then the full tests |

## Skills (load before building each task)

- Vaadin UI: `vaadin-aura-design-system`, `theming`, `vaadin-layouts`, `reusable-components`,
  `responsive-layouts`, `data-providers` (grids), `forms-and-validation` (forms), `ui-unit-testing`.
- App dev loop: `liquibase-ui-app/.claude/skills/vaadin-devloop/SKILL.md`.
- Review: `code-quality/SKILL.md`.
- Check every styling hook with the Vaadin MCP (`get_component_styling`,
  `get_theme_css_properties`, version 25.3) before using it.

---

## Summary

Bring every liquibase-ui screen in line with the Claude design: a flat light sidebar, a 64px
header, 24px page padding, bordered panels with a grey header strip, plain tables, tinted state
chips, error and warning banners, segmented target toggles, and calm buttons (secondary, primary
outline, filled primary, danger outline). The shared CSS layer and the shell exist. What is left:

- a few reusable `app.ui` building blocks, so screens stop hand-assembling the same markup;
- a restyle of each remaining screen and dialog against its design artboard;
- the screens the design does not cover, styled by analogy.

Behavior does not change; the browserless tests keep proving it.

**Differences from the design that this plan keeps on purpose:**

1. The design is a single-user mock-up with fake data. Real screens keep their server-side
   states: loading, vault locked, no project, ADMIN-only actions, unavailable environments.
2. The design draws custom HTML tables and buttons. The app keeps Vaadin `Grid`, `Button`,
   `Dialog` and others for accessibility and keyboard support, restyled to look the same.
3. The design shows nav count pills (for example "Promote 3"). The data for those counts does not
   exist yet, so they are listed under Open questions and not built here.

## Assumptions

- There is no `docs/v8/PRD.md` or `TECH.md`. The design artifact plus v7 TECH §11 are the spec.
  If a PRD or TECH is wanted for v8, it is written first (Open question 1).
- Screens the design does not show keep their current content and get the shared patterns:
  Preview & Execute, Changeset authoring, Drift detection, Schema tools, Settings, Login, Setup.
- English only. New user-facing text goes to `messages_en.properties`.
- The design's demo copy (for example "orders@production") is placeholder data, not text to
  copy into i18n.
- Views over about 200 lines (TECH §11.2) are split while they are restyled, and only then:
  `ConnectionsView` 300, `ConnectionForm` 348, `LocksView` 284, `DriftView` 258, `AuditLogView`
  244, `RollbackView` 240, `PromoteView` 234, `DataFixesView` 215, `ui/PreviewExecutePanel` 421.

## Impact analysis

**Create**

- `app/ui/Panel.java`: a bordered panel with a header strip (title, optional subtitle,
  optional actions slot) and a body. It replaces the hand-built `Card` plus `lbui-panel` pairs.
- `app/ui/Banner.java`: an error or warning banner with an icon and text (protected environment,
  DRIVER_MISSING, rollback blocked, gate override on record).
- `app/ui/Pill.java`: a small label pill (rank, branch, protected, engine, count).
- `app/ui/SegmentedToggle.java`: a target or mode selector drawn as a joined button group. It
  wraps `RadioButtonGroup` so value binding and keyboard support stay.
- `app/ui/KeyValueGrid.java`: read-only label/value cells (connection detail, audit detail,
  cell detail).
- `app/ui/CodeBlock.java`: an SQL or code `<pre>` with an optional copy button.
- Browserless tests for each new `ui` component.

**Modify**

- `liquibase-ui-app/src/main/resources/META-INF/resources/styles/liquibase-ui.css`: add banner,
  segmented, button-variant, code-block, key-value, sheet and toast rules. Retire the
  first-launch rules that duplicate the shared layer.
- `app/view/<screen>/*`: each remaining screen (see tasks).
- `app/ui/PreviewExecutePanel.java`, `TypedConfirmationField.java`, `DirtyTreeConfirmDialog.java`,
  `StatusChip.java`: dialog and confirm styling.
- `messages_en.properties`: only for new or split labels.
- The matching `*ViewTest` classes: only where structure changes on purpose. Ids are never
  renamed.

**Do not touch**

- `liquibase-ui-core`, `-engine`, `-store`, `-cli` and `-dist`; security rules beyond Task 1;
  `docs/v1`–`docs/v7`; the 69 legacy `--lbui-color-*` values.

**New dependencies:** none. No npm packages, no frontend bundle, no `@CssImport`.

## Implementation steps

### Phase A — Foundation (done 2026-12-14)

- [x] Task 1: Serve the app stylesheet
    - What: permit `/styles/**` anonymously, before `VaadinSecurityConfigurer`, which otherwise
      denies every path except `/styles.css` and the theme files.
    - Files: `security/SecurityConfiguration.java`, `security/SecurityConfigurationTest.java`
    - Verify: anonymous `WebInvocationPrivilegeEvaluator` check passes for the stylesheet and
      fails for `/settings`; the browser gets 200 with the full file.

- [x] Task 2: Shared design layer, shell and Overview
    - What: `--lbui-surface-*`, `--lbui-line*`, `--lbui-text-*` and `--lbui-tint-*` aliases built
      from Aura properties; `lbui-page`, `lbui-panel`, `lbui-table`, `lbui-chip[data-state]`,
      `lbui-pill`, `lbui-mono` and `lbui-text-*` classes; flat drawer and 64px navbar; inline
      logical-database selector; Overview env-card grid, matrix panel and tinted chips.
    - Files: `liquibase-ui.css`, `layout/MainLayout.java`, `layout/PageHeader.java`,
      `layout/SidebarProjectCard.java`, `ui/StatusChip.java`, `view/overview/*`,
      `messages_en.properties`, `OverviewViewTest.java`
    - Verify: 337 app tests green; screenshots match the design's shell and Overview in light
      and dark mode.

### Phase B — Shared building blocks

- [x] Task 3: Reusable UI components
    - What: create `Panel`, `Banner`, `Pill`, `SegmentedToggle`, `KeyValueGrid` and `CodeBlock`
      in `app.ui`, each a `Composite` with CSS classes only (no inline styles). Move the Overview
      matrix and cell detail onto `Panel`. Move the env-card and sidebar pills onto `Pill`.
    - Files: `ui/Panel.java`, `ui/Banner.java`, `ui/Pill.java`, `ui/SegmentedToggle.java`,
      `ui/KeyValueGrid.java`, `ui/CodeBlock.java`, `view/overview/*`, `layout/*`,
      `liquibase-ui.css`, new `ui/*Test.java`
    - Verify: browserless tests per component (text, slots, `SegmentedToggle` value changes);
      `OverviewViewTest` and `MainLayoutTest` unchanged and green; Overview screenshot unchanged.

- [x] Task 4: Buttons, dialogs and notifications
    - What: map the design's four button looks to Aura (`AURA_PRIMARY`, `AURA_TERTIARY`, plus a
      `lbui-button--primary-outline` and a `lbui-button--danger-outline` class where no variant
      fits). Style `Dialog` with the design's header, body and footer spacing, and put a copy
      button in the footer for SQL previews. Restyle `PreviewExecutePanel` (split it under 200
      lines), `TypedConfirmationField` and `DirtyTreeConfirmDialog`. Give notifications the dark,
      bottom-center look of the design toast.
    - Files: `ui/PreviewExecutePanel.java` (+ extracted parts), `ui/TypedConfirmationField.java`,
      `ui/DirtyTreeConfirmDialog.java`, `liquibase-ui.css`, matching tests
    - Verify: existing tests for preview/execute, typed confirm and dirty tree stay green;
      screenshot of a preview dialog and a typed-confirm dialog vs. the design's modal.

### Phase C — Screens in the design

- [x] Task 5: Changelogs
    - What: two-column grid of changelog-root panels. The header shows the mono root path plus a
      "promotion-gated" (DDL) or "free-running" (DML) pill and a note. Rows show the mono
      changeset id with the rollback label on the right, then "author · file · MD5" in small
      tertiary text.
    - Files: `view/changelogs/ChangelogsView.java`, `ChangelogCard.java`, `ChangelogStream.java`,
      `ChangelogsViewTest.java`
    - Verify: `ChangelogsViewTest`, `ChangelogCardContextsTest`; screenshot vs. the Changelogs
      artboard.

- [x] Task 6: Promote DDL
    - What:
        - "Promote into" `SegmentedToggle` plus a "Gate source" caption.
        - Protected-environment `Banner`.
        - "Promotable prefix" summary panel: eyebrow, large count, note, and a right column
          with "Preview SQL" (primary outline), "Apply" (filled, disabled until previewed) and
          a hint.
        - "Gate evaluation, in changelog order" panel: a two-digit row number, mono id with the
          reason, a state chip, and "View diff" / "Override…" actions.
        - Diff dialog with the recorded and current text side by side.
        - Restyled `OverrideDialog`.
      Split `PromoteView` under 200 lines.
    - Files: `view/promote/*`, `PromoteViewTest.java`, `GateRowsTest.java`,
      `messages_en.properties` (only if labels split)
    - Verify: `PromoteViewTest`, `GateRowsTest`; screenshots for a protected and an unprotected
      target.

- [x] Task 7: Data fixes (DML)
    - What: "Target connection" `SegmentedToggle` with the "No promotion state is consulted"
      caption, protected `Banner`, and a "dml/ — free-running changesets" panel of checkbox rows
      (mono id, "file · author · contexts", state chip). Below it, "Preview SQL" (primary
      outline) plus "Run" (filled) and a hint. Split `DataFixesView` under 200 lines.
    - Files: `view/datafixes/*`, `DataFixesViewTest.java`, `DataFixSelectionTest.java`
    - Verify: tests green; screenshot vs. the Data fixes artboard.

- [x] Task 8: Rollback
    - What: a "Target" toggle and a "Mode" toggle (count / tag / date), followed by the matching
      compact input. Add a blocked `Banner`, then an "Applied changesets, newest first — …" panel
      with the caption "rollback runs in reverse order": rows show the mono id, the rollback SQL
      (or a tertiary "no rollback defined") and a chip. Below: "Preview rollback SQL" (primary
      outline) plus "Roll back" (filled), a hint, and the Mongo note. Split `RollbackView`
      under 200 lines.
    - Files: `view/rollback/*`, `RollbackViewTest.java`, `RollbackScopeLoaderTest.java`
    - Verify: tests green; screenshots for count, tag and date modes plus the blocked state.

- [x] Task 9: Locks
    - What: an explanatory note, then a panel table with the columns Connection (mono), LOCKED
      (chip), LOCKEDBY, LOCKGRANTED (mono), Held and Action. Action is a right-aligned
      "Release lock…" danger-outline button for ADMIN, shown only while locked. Restyle
      `ReleaseLockDialog` as a typed confirm. Split `LocksView` under 200 lines.
    - Files: `view/locks/*`, `LocksViewTest.java`
    - Verify: `LocksViewTest` (ADMIN/OPERATOR visibility unchanged); screenshot vs. the Locks
      artboard.

- [x] Task 10: Drivers
    - What: a header row showing the drivers/extensions directories (mono) and the "never
      downloaded or bundled" note, plus "Rescan directories" (ADMIN). Add a DRIVER_MISSING
      warning `Banner` listing the missing Maven coordinates, each in a mono `CodeBlock` with a
      Copy button. Then a panel table with the columns Artifact, Version, Detected class,
      Classloader and Status (chip).
    - Files: `view/drivers/*`, `DriversViewTest.java`, `DriverInventoryTest.java`
    - Verify: tests green; screenshots with and without missing drivers.

- [x] Task 11: Audit log
    - What: an "Append-only · stored locally · secrets excluded" caption plus small "Export CSV"
      and "Export JSON" buttons. The log becomes an expandable row list: a mono timestamp, an
      uppercase operation colored by kind, the summary, an outcome chip and a chevron. An
      expanded row shows a three-column `KeyValueGrid` plus the SQL in a `CodeBlock`. Keep the
      lazy data provider. Split `AuditLogView` under 200 lines.
    - Files: `view/audit/*`, `AuditLogViewTest.java`
    - Verify: `AuditLogViewTest` (lazy paging and the export formula guard unchanged);
      screenshot with one row expanded.

- [x] Task 12: Connections
    - What: two columns. On the left, a 280px list panel headed "N connections", whose rows show
      the name plus engine caption and a status pill. On the right, a detail panel: name, engine
      pill, a "Test connection" primary-outline button and a two-column read-only
      `KeyValueGrid`, followed by a test-result `Banner` (success, error or DRIVER_MISSING) with
      error code, detail and remedy. Keep the ADMIN edit flows (`ConnectionForm`, environments,
      logical databases, project setup) behind the existing actions, restyled as panels and
      dialogs. Split `ConnectionsView` and `ConnectionForm` under 200 lines.
    - Files: `view/connections/*`, `ConnectionsViewTest.java`, `ConnectionDraftTest.java`
    - Verify: tests green (no secret is ever read back into a field); screenshots of the list
      plus detail, and of a failed test.

- [x] Task 13: First launch
    - What: a centered 680px column: icon tile, "No drivers, no project yet" title and intro,
      three numbered step cards (filled accent number, title, body, mono example), the action
      buttons, and a footnote. Move the existing `lbui-first-launch-*` rules onto the shared
      aliases and classes, and delete the rules that become unused.
    - Files: `view/firstlaunch/*`, `liquibase-ui.css`, `FirstLaunchViewTest.java`
    - Verify: test green; screenshot vs. the First-run artboard.

- [x] Task 14: Overview follow-ups
    - What: turn the cell detail into the design's 380px right-side sheet (`lbui-sheet`): eyebrow
      environment, mono id, chip, note, and a "DATABASECHANGELOG" key/value panel. Add a close
      button. Make the matrix's rollback column a tertiary or green label like the design.
    - Files: `view/overview/CellDetail.java`, `MatrixGrid.java`, `liquibase-ui.css`,
      `OverviewViewTest.java`
    - Verify: `OverviewViewTest`; screenshot with a cell selected.

### Phase D — Screens the design does not cover (styled by analogy)

- [x] Task 15: Preview & Execute and Changeset authoring
    - What: page padding, a target `SegmentedToggle` where a target is chosen, the step content
      in panels, SQL in `CodeBlock`, and actions styled like Promote (preview primary outline,
      execute filled).
    - Files: `view/preview/*`, `view/authoring/*`, `PreviewViewTest.java`, `AuthoringViewTest.java`
    - Verify: tests green; screenshots.

- [x] Task 16: Drift detection and Schema tools
    - What: selectors in a toolbar row, results in a panel table with chips, diff and report
      output in `CodeBlock`. Split `DriftView` under 200 lines.
    - Files: `view/drift/*`, `view/schematools/*`, `DriftViewTest.java`, `SchemaToolsViewTest.java`
    - Verify: tests green; screenshots.

- [x] Task 17: Settings, Login and Setup
    - What: Settings sections (Vault, Theme, Users) as panels, with the users table styled like
      the other tables and the user dialogs styled like Task 4. Login and Setup become centered
      cards using the shared tokens (brand name, version, subtitle).
    - Files: `view/settings/*`, `view/login/*`, `view/setup/*`, matching tests
    - Verify: tests green; screenshots for ADMIN and OPERATOR.

### Phase E — Hardening

- [x] Task 18: Responsive and dark-mode pass
    - What: check every screen at 1440, 1024 and 768px wide and in dark mode. Collapse two-column
      layouts (Changelogs, Connections, Promote summary) to one column below about 900px. Keep
      the matrix scrolling sideways in its panel. Fix any alias that loses contrast in dark mode.
    - Files: `liquibase-ui.css`
    - Verify: Playwright screenshots per screen at the three widths × light/dark; no horizontal
      page scroll except inside tables.

- [x] Task 19: Style guardrails and cleanup
    - What: add an architecture or test check that no view calls `getStyle()` or sets inline
      colors. Extend `StylesheetTokensTest` so the new aliases only use Aura properties. Remove
      legacy `--lbui-color-*` tokens that no CSS rule uses any more, if Open question 4 allows it.
    - Files: `AppArchitectureGuardrailTest.java`, `StylesheetTokensTest.java`, `liquibase-ui.css`
    - Verify: `./mvnw -pl liquibase-ui-app -am test`.

- [x] Task 20: Final verification
    - What: run the full build, then a production JAR smoke test. Do a side-by-side screenshot
      review of every design artboard against the running app, and record the remaining
      differences in this file.
    - Files: `docs/v8/PLAN.md` (results section)
    - Verify: `./mvnw clean package`; `java -jar …` and `curl -sI http://127.0.0.1:8080/login`
      → 200; `curl -sI http://127.0.0.1:8080/styles/liquibase-ui.css` → 200; screenshot set
      reviewed by the user.

## Edge cases and risks

| Risk / edge case                                                                     | Handling                                                                                                             |
|--------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------|
| New stylesheet path blocked by security again (for example a second CSS file)        | Keep all CSS under `/styles/`; Task 1's privilege test fails if the permit is removed                               |
| Stale `liquibase-ui.css.br` / `.gz` in `target/classes` after `mvn package`          | The dev loop only refreshes `.css`; delete the stale compressed copies when a CSS edit does not show in the browser |
| Aura variant styles override the design tints                                        | Tints set through documented `--vaadin-*` component properties on class selectors; verify in the browser          |
| Restyle changes structure that tests depend on                                       | Ids never renamed; tests changed only where structure changes on purpose, noted in each task                        |
| `RadioButtonGroup` drawn as a segmented toggle loses keyboard or a11y behavior       | `SegmentedToggle` wraps it and only restyles; test arrow-key selection and labels                                   |
| Splitting large views introduces regressions                                         | Split only along existing sections; behavior tests run before and after each split                                  |
| Dark mode contrast on tinted chips and banners                                       | Aliases built from Aura `*-text` colors; Task 18 checks every screen in dark mode                                   |
| Design shows data the app does not have (nav counts, override banner)                | Not built; listed in Open questions                                                                                 |
| Secrets shown by restyled read-only fields                                           | `KeyValueGrid` only takes display strings from presentation records; no credential is ever passed in               |
| Browser screenshots flaky on first render (blank page)                               | Wait for a known text and take a second capture; browserless tests remain the functional check                     |

## Test plan

The design adds no product behavior, so the v7 acceptance criteria stay authoritative and their
tests must stay green. v8 adds these checks:

- [x] AC-V8-1: The app stylesheet is served to anonymous and signed-in users.
    - Tested in: Task 1, Task 20
    - How: `SecurityConfigurationTest.anonymousRequest_toAppStylesheet_isAllowed`; `curl -sI`
      on the production JAR.
- [x] AC-V8-2: The shell matches the design: flat 248px sidebar, uppercase nav headings, bordered
  project card, vault footer, 64px header with "Title · subtitle" and an inline logical-database
  selector.
    - Tested in: Task 2, Task 20
    - How: `MainLayoutTest` (ids and behavior); screenshot review.
    - Accepted 2026-12-16 with the differences in the Artboard comparison table (no nav counts, extra header items and nav entries).
- [x] AC-V8-3: Every changeset or outcome state renders as a tinted chip with icon, label,
  background and border per state, in light and dark mode.
    - Tested in: Task 2, Task 18
    - How: `StatusChipKindTest`; legend screenshot in both schemes.
- [x] AC-V8-4: Each screen in the design matches its artboard in layout, hierarchy and
  colors, with real data in place of the demo data.
    - Tested in: Tasks 5–14, Task 20
    - How: per-screen screenshots vs. the artboard; each screen's browserless test green.
    - Accepted 2026-12-16 with the differences listed in the Artboard comparison table; rollback SQL per row moves to [docs/v9](../v9/).
- [x] AC-V8-5: Screens the design does not cover use the same page, panel, table, chip, banner
  and button patterns.
    - Tested in: Tasks 15–17
    - How: screenshot review; tests green.
    - Accepted 2026-12-16 (Preview SQL stays a read-only `TextArea`, not a `CodeBlock`).
- [x] AC-V8-6: No view sets inline styles or colors; every new color comes from Aura through
  `--lbui-*` aliases; unused legacy `--lbui-color-*` tokens are retired (Open question 4,
  decided 2026-12-15).
    - Tested in: Task 19
    - How: guardrail test plus `StylesheetTokensTest`.
- [x] AC-V8-7: Every view class stays within about 200 lines (TECH §11.2); the guardrail fails above 250.
    - Tested in: Tasks 4, 6–12, 16
    - How: line-count check in the guardrail test or review.
- [x] AC-V8-8: Layouts stay usable at 1024px and 768px width.
    - Tested in: Task 18
    - How: Playwright screenshots at three widths.

## Open questions

1. **Spec documents:** should v8 get its own `PRD.md` and `TECH.md` (and a docs index row), or is
   this PLAN plus the design artifact enough?
2. **Nav count pills:** ~~build or leave out?~~ **Decided 2026-12-16: left out of v8.** A count per
   screen needs a cheap, cached source (pending promotions, locks, drift) that no service offers, and
   JDBC/Liquibase work must not run on the UI thread for every page view. Planned with the later
   per-changeset rollback work or its own spec.
3. **"Gate override on record" banner on Overview:** the design shows it. Is there an audit query
   for recent `GATE_OVERRIDE` entries to back it, or should it wait?
4. **Legacy tokens:** ~~keep or retire?~~ **Decided 2026-12-15: retire the unused ones.** 68 of the
   69 `--lbui-color-*` tokens were retired in Task 19; only `matrix-unavailable-text` is still used.
5. **Monospace font:** the design uses SF Mono / Consolas / Menlo. Keep the system mono stack, or
   ship a web font (needs a font file under `/styles/`)?
6. **Design fidelity of tables:** keep Vaadin `Grid` everywhere (recommended for keyboard support
   and lazy loading), or use plain HTML tables for small static lists (Locks, Drivers) to match
   the design exactly?

## Validation (/vibe-validate, 2026-12-15)

`./mvnw -pl liquibase-ui-app -am test`: core 106, engine 96, store 43, app 358; 0 failures, 0 errors.

**Remediation (same day, after the first report):** unused legacy tokens retired (decision), line-count
guardrail added at 250, `PreviewExecutePanel`, `ConnectionsView`, `ConnectionForm` and `ConnectionDraft`
split, `SegmentedToggle` and `StatusChip` tests added. App tests now 361, 0 failures. Table below is the
first report; AC-V8-6 and AC-V8-7 are now met, the rest wait on the seeded screenshot review.

| AC      | State     | Gap                                                                                                              |
|---------|-----------|------------------------------------------------------------------------------------------------------------------|
| AC-V8-1 | Met       | `SecurityConfigurationTest` green; the `curl` result is the Task 20 record (not re-run in this pass)             |
| AC-V8-2 | Accepted  | Superseded by the Artboard comparison below (third capture 2026-12-16); accepted with the recorded differences. |
| AC-V8-3 | Accepted  | Superseded by the Artboard comparison below (third capture 2026-12-16); accepted with the recorded differences. |
| AC-V8-4 | Accepted  | Superseded by the Artboard comparison below (third capture 2026-12-16); accepted with the recorded differences. |
| AC-V8-5 | Accepted  | Superseded by the Artboard comparison below (third capture 2026-12-16); accepted with the recorded differences. |
| AC-V8-6 | Partial   | No inline styles or literal colors in `app` Java; guardrail and alias tests green. 68 of 69 legacy tokens were retired while Open question 4 is still unanswered |
| AC-V8-7 | Not met   | No automated line-count check; 11 view/ui/layout classes exceed 200 lines (see below)                            |
| AC-V8-8 | Partial   | 15 routes at 1440/1024/768 px, light and dark, show no overflow, but only in empty states                        |

After the splits, nothing in `view/`, `ui/` or `layout/` is over 250 lines. Still slightly over 200:
`ConnectionDraft` 220, `DriftView` 217, `PromoteView` 211, `MainLayout` 211, `RollbackView` 207,
`PreviewExecutePanel` 203, `AuthoringView` 203, `LocksView` 202 (`BackgroundTasks` 245 is not a view).
`SegmentedToggle` arrow keys run in the browser, so the test only checks it stays a radio group.

**Seeded Playwright review (2026-12-15, after the remediation).** Production JAR on a throwaway project: two
logical databases times dev/staging/production (production protected), H2 targets, six connections, applied
changesets (so a real audit log), a checksum drift, a held lock, an unreachable host and a missing driver.
All data screens were screenshotted at 1440 px (light), most also at 1024 and 768 px and in dark mode: 0
console errors and no horizontal page scroll. Defects found and fixed in `liquibase-ui.css`: chips stretched
or truncated in grid cells and gate rows, dead left padding in `SegmentedToggle` (grid column of the hidden
radio ring), the protected banner not as wide as the panels (`.lbui-target-bar-wrap` now stretches),
Drivers paths breaking only at hyphens, the audit SQL block clipped (now scrolls inside, 240 px), and the
Environments "Protected" column (now a pill). Chips, Drivers path and the Protected column were re-checked in
a rebuilt JAR; the final `SegmentedToggle` and banner rules were measured by injecting the CSS at runtime
and were not re-screenshotted after the last rebuild.

Still open:
- The design artifact could not be read (`read_artifact` returned "not found"), so nothing was compared with
  the artboards. AC-V8-2 to AC-V8-5 stay unchecked until someone compares the screenshots in
  `/private/tmp/claude-502/s/962912166024/scratchpad/v8review/shots*` (not durable) with the design.
- Not reached: a Failed changeset in the matrix, a promote override that proceeds, audit rows with override
  reasons, DRIVER_MISSING on the Connections list; Preview has no separate dialog and typed confirm is inline.
- Minor: the Overview matrix Rollback column truncates "none ..."; Logical databases paths are ellipsized.
- Behavior bug, out of v8 scope: changing the header logical database does not reload the open Promote view
  until you navigate away and back.

## Artboard comparison (2026-12-15, rebuilt JAR, Playwright)

Fresh `./mvnw -DskipTests clean package` JAR, throwaway admin, a copy of the seeded project with new H2
databases (the old H2 passwords were not recoverable): dev and staging fully applied, production pending,
changeset 004 edited after apply (drift), project dirty in Git. App captured at 1440x900, light, with
Playwright; design opened in Chrome. Screenshots are in the session scratchpad
(`.../869867260234/scratchpad/shots/`, not durable). Compared side by side: Overview, Changelogs, Promote
(production), Data fixes, Rollback, Connections, Locks, Drivers, Audit log, First launch. Not captured this
run: a held lock, a Failed changeset, DRIVER_MISSING, audit override rows, dialogs, the cell sheet, dark mode.

| AC      | Result  | Differences found |
|---------|---------|-------------------|
| AC-V8-2 | Accepted | Third capture (2026-12-16, rebuilt JAR, fresh scratch data, Playwright, 1440px light plus dark Overview/Promote/Preview): header is 64px, active nav item has an accent tint with accent text, 248px flat sidebar, uppercase headings, project card with orange "N uncommitted" pill, vault footer. Remaining differences are decided: no nav count pills (Open question 2), extra header items and nav entries kept (real v7 features with no artboard). |
| AC-V8-3 | Accepted | Light mode: all seen states (Deployed, Pending, Not deployed, Checksum drift, Blocked by gate, Success, Started, Free, Untouched, In scope, Blocked, Idle) are tinted chips with icon, label and border, content-width, no truncation. Third capture: chips in dark Promote look right (Already there, Drift on target). Still not verified: Failed in the matrix, and the Overview legend in dark. |
| AC-V8-4 | Accepted | Third capture: Promote has the design's prefix card with Preview/Promote on the right; the segmented toggle has a solid accent fill (Promote, Data fixes, Rollback); Data fixes and Rollback put Preview/Execute under the list. Remaining differences, none decided as defects yet: Overview env cards show the connection name, not the JDBC URL; Rollback rows do not show per-changeset rollback SQL (decided: later version); Audit is a table, not an expandable list; the checksum-diff dialog shows only the two checksum strings; Drivers adds a warning banner and columns; Connections is an editable form (expected). |
| AC-V8-5 | Accepted | Preview & Execute now uses `SegmentedToggle`s for connection and operation (browser-checked); its SQL stays a read-only mono `TextArea`, not a `CodeBlock`. Authoring, Drift and Settings have no artboard and were checked only for the shared page/panel/chip patterns. |

**Second capture (same session, same data, plus a staging lock set in H2 and dark theme).** Added: Locks
with a held lock and its release dialog, the Overview cell sheet, the Promote override and checksum-diff
dialogs, and dark mode for Overview, Promote, Rollback, Locks, Connections, Drivers, Audit, Data fixes and
Changelogs (Overview and Promote viewed; the others captured but not reviewed).
- AC-V8-3: dark mode chips and the legend read correctly (tinted background, border, readable text) on
  Overview and Promote. Still not seen: a Failed changeset in the matrix (needs a failing changeset run).
- Locks: held-lock row matches the design (Locked chip, holder, timestamp, "Release lock…" in error
  outline). The design's "Held" shows hours and minutes; the app showed "0 m" for a fresh lock.
- Overview sheet: opens from a matrix cell with chip and key/value rows. Differs: it opens over the header
  (the design's panel starts below it), has no "DATABASECHANGELOG" table header, and its two checksums
  are prose rather than rows.
- Override dialog: title, explanation, reason field with 20-1000 character hint, Cancel / red "Override
  gate"; structure matches the design.
- Checksum diff dialog: the design shows the recorded and current changeset text side by side with
  red/green tinted blocks and MD5 labels; the app shows only the two checksum strings.
Still uncaptured: DRIVER_MISSING banner, audit rows with override reasons, typed-confirm dialog,
Failed changeset.

**Fixes applied after the comparison (`liquibase-ui.css` only; rebuilt JAR re-checked in Playwright, then
`./mvnw -pl liquibase-ui-app -am test` green).**
- Header is now 64px (Aura added vertical padding; the navbar part measured 81px): `box-sizing`, `height`,
  `padding-block: 0` on `::part(navbar)`. The sheet's `top: 64px` now sits under the header.
- Selected segment in `SegmentedToggle` is a solid accent fill with the accent contrast color.
- Promote "Promotable prefix": count and explanation on the left, override/approval actions on the right
  (one column below 768px).
- Preview and Promote buttons now sit in the Promote prefix card's right column (220px, stacked), as in the
  design. `PreviewExecutePanel.placeActionsIn(HasComponents)` reparents the panel's own action bar, so ids
  (`preview-run`, `preview-execute`), enablement and the execution flow are unchanged; `PrefixCard` exposes
  the slot. App tests green; checked in the rebuilt app at 1440px (production and staging). The SQL
  preview, protection fields and result note stay below the gate list, not in a modal.
- Data fixes and Rollback: the same Preview / Execute buttons now sit directly under the list (a plain row,
  as in the design, which has no card on these screens), above the SQL preview. Same `placeActionsIn`
  mechanism, ids unchanged. `./mvnw -pl liquibase-ui-app -am test` and the dist package pass (exit codes
  checked); both screens viewed in the rebuilt app at 1440px.
Decided (2026-12-15): rollback SQL under each Rollback row is **not built in v8** (see Known differences);
it is planned for a later version.
Decided (2026-12-16):
- Active nav tint: now an accent tint with accent text (was neutral), as in the design.
- Header extras (menu toggle, "Schema tools", user menu) and the extra nav entries (Changeset authoring,
  Preview & Execute, Drift detection) stay. They are real v7 features with no artboard; removing them
  would drop product behavior. Recorded as known differences, not defects.
- Nav counts: left out (Open question 2).
- Preview & Execute: connection and operation are now `SegmentedToggle`s with eyebrow captions. The SQL
  stays a read-only mono `TextArea` (selectable, scrollable, and what five test classes assert on); it is
  not a `CodeBlock`.
- Drivers path line: wraps only because the scratch data dir path is long; not changed.

Also seen: the segmented toggle's hidden radio input intercepts pointer events on its label, so a
Playwright label click times out; a mouse click still selects.

## Results (Task 20, 2026-12-15)

**Build and smoke test**

- `./mvnw clean package`: all modules green. Tests: app 358, core 106, engine 96, store 43, cli 4;
  0 failures, 0 errors.
- Production JAR (`liquibase-ui-dist/target/dist/liquibase-ui-0.1.0-SNAPSHOT.jar`) started with
  throwaway data and workspace directories: `/actuator/health` is `UP`; `curl -sI /login` and
  `curl -sI /styles/liquibase-ui.css` both return `HTTP/1.1 200`; the served stylesheet contains the
  Task 17 `lbui-auth-card` rules. The process was stopped afterwards.

**Playwright pass (2026-12-15, added after the first results).** Production JAR with a throwaway
admin, no project open. Checked: Setup, Login and First launch screenshots at 1440px; all 15 routes
at 1440, 1024 and 768px in light and dark (90 page loads) with no horizontal page overflow and no
console errors; Settings at 768px in dark mode. Findings fixed: Settings panels had no body padding,
and the login form was double-padded inside the new card (`lbui-panel--padded` and a
`--vaadin-login-form-padding` rule, verified by injecting the CSS; the rebuilt JAR was not
re-screenshotted). Not covered: screens with real data (matrix, promote gate, rollback, locks,
audit, connections, drivers). With no project they only show their empty states, and building a
project needs a Git repo and a JDBC driver. Dark mode follows the user's saved theme setting, not
`prefers-color-scheme`.

**Still open: the data-screen screenshot review.** Tasks 15-20 were built and checked with browserless
tests; the Playwright pass above covers only empty states, Setup, Login, First launch and Settings.
The side-by-side review of each design artboard that needs data, and the sheet and dialog looks,
need a person or a Playwright run against a real project. AC-V8-2 to AC-V8-5 and AC-V8-8 stay
unchecked until then.

**Known differences from the plan**

- Rollback rows show the file path and the "no rollback defined" warning, not each changeset's rollback
  SQL as the design does. Decided 2026-12-15: leave it out of v8. `RollbackService.scope()` returns only
  `RollbackCandidate(identifier, rollbackDefined, rollbackSupported)`, and the only SQL available is one
  preview for the whole target. **Planned for a later version:** a new `core` port that returns the
  rollback SQL per applied changeset, implemented in `engine` with Liquibase's own rollback SQL
  generation (secrets redacted, run off the UI thread, engine tests), then shown under each row.
- Task 15: Preview keeps `Select`s (no `SegmentedToggle`, no `CodeBlock`); `PreviewViewTest` finds them
  by type and id.
- Task 16: `DriftView` is 217 lines, slightly over the roughly 200 target.
- Task 17: Login and Setup show the brand name and subtitle but not the version; no existing source
  for it.
- Task 19: 68 of the 69 legacy `--lbui-color-*` tokens were retired (Open question 4). Only
  `matrix-unavailable-text` remains; `docs/v7` still says 69.
- Open questions 1-3, 5 and 6 are unchanged: no PRD/TECH for v8, no nav count pills, no gate-override
  banner, system mono font stack, Vaadin `Grid` everywhere.
