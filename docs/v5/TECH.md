# Technical Specification — liquibase-ui (v5 / P1)

| Field       | Value                            |
|-------------|----------------------------------|
| Version     | docs/v5 — Post-v1 extensions     |
| Builds on   | [docs/v4/TECH.md](../v4/TECH.md) |
| Source PRD  | [PRD.md](./PRD.md)               |
| Visual spec | [docs/mockups/](../mockups/)     |

### Scope

Extension points and module touchpoints for P1 features. No new core architecture — implement within
existing v3 mockup shell. FR-16 fills sidebar git badge slots; FR-20 adds theme token remap.

---

## 1. Extension strategy

| FR    | Primary modules                 | Integration approach                                                                    |
|-------|---------------------------------|-----------------------------------------------------------------------------------------|
| FR-16 | `engine` (optional JGit), `app` | Read-only Git status → `SidebarProjectCard` badges; warn in `ExecutionService` pre-hook |
| FR-17 | `engine`                        | Liquibase `diff`, `generate-changelog` via existing facade                              |
| FR-18 | `app`, `store`                  | New wizard views; write changelog files under project root                              |
| FR-19 | `engine`, `app`                 | On-demand diff vs expected; no background scheduler in v5                               |
| FR-20 | `app`                           | Theme CSS variables + preferences; light = v3 tokens                                    |
| FR-21 | `store`, `core`                 | Importer maps `liquibase.properties` → descriptor DTOs                                  |
| FR-22 | `engine`                        | SSH tunnel as connection pre-step; credentials unchanged                                |

All new Liquibase calls remain in `engine`. Controllers stay thin.

---

## 2. FR-16 — Git awareness (mockup project card)

### 2.1 GitStatusPort

```text
GitStatusPort (core port, engine adapter)
├── currentBranch(projectRoot) → Optional<String>
├── uncommittedCount(projectRoot, paths) → int
└── isDirty(projectRoot, paths) → boolean
```

Default `paths`: project `ChangelogRoots` (ddl + dml). Optional setting: entire repository.

JGit (or libgit2 JNI) lives in `engine` module only.

### 2.2 UI bindings

Extend `SidebarProjectCard` / `ProjectStateViewModel`:

```text
branchBadge.visible ← branch.isPresent()
branchBadge.text    ← branch.orElse("")
uncommittedBadge.visible ← count > 0
uncommittedBadge.text    ← "{count} uncommitted"  // i18n plural
```

Style classes unchanged from v3 mockup: `.badge-branch` (gray), `.badge-uncommitted` (orange).

Refresh on project open and optional periodic refresh (e.g. 30 s) off FX thread.

### 2.3 Dirty-tree execution warning

`ExecutionService` (or app-layer decorator) calls `GitStatusPort` before `execute()` for
`PROMOTE_DDL`, `DML_EXECUTE`, `ROLLBACK_*` operation types.

If dirty: show `Alert` with i18n `git.dirtyWarning.*`; proceed only on user confirm. Log
acknowledgment in audit metadata (optional field — not blocking).

---

## 3. FR-20 — Dark mode (token remap)

### 3.1 Stylesheet structure

```text
css/
├── app.css              # shared structure, spacing, component classes
├── theme-light.css      # v3 mockup tokens (default)
└── theme-dark.css       # remapped tokens only
```

Scene loads `app.css` + active theme. Toggle in Settings or menu — not sidebar item.

### 3.2 Token remap table (dark)

| Token              | Light (mockup) | Dark                                |
|--------------------|----------------|-------------------------------------|
| Page background    | `#F9FAFB`      | `#1a1d21`                           |
| Card surface       | `#FFFFFF`      | `#252830`                           |
| Primary text       | `#111827`      | `#f3f4f6`                           |
| Muted text         | `#6B7280`      | `#9CA3AF`                           |
| Active nav bg      | light blue     | `#1e3a5f`                           |
| Status chip colors | mockup hues    | same hue family, adjusted luminance |

Component class names (`nav-item-active`, `status-deployed`, etc.) unchanged — only `-fx-*` values
differ per theme file.

### 3.3 Constraints

- Do NOT fork FXML per theme.
- Do NOT change sidebar nav item count or grouping.
- TestFX: smoke test one screen per theme (Overview + Promote DDL).

---

## 4. FR-17–19, FR-21–22 touchpoints

- **FR-17/19:** New menu item `Tools → Schema diff…` or Workspace sub-action — register in
  `NavigationShell` as modal/wizard, not sidebar sibling to Overview.
- **FR-18:** Wizard writes files; refresh Changelogs view on completion.
- **FR-21:** Importer dialog from First launch secondary link or Connections toolbar.
- **FR-22:** Collapsible "SSH tunnel" section in Connections detail form; mockup 6 grid preserved.

---

## 5. Constraints

- `core` MUST remain free of JavaFX and JGit.
- No new direct writes to Liquibase tracking tables.
- FR-17/19 mutations follow v2 preview/plan/audit pipeline.
- FR-21 importer MUST NOT embed secrets in YAML output.
- P1 screens MUST NOT add a second top-level navigation model (see v6).

---

## 6. Testing

Each P1 feature adds unit tests in touched modules + one UI or integration test proving no P0
regression on promotion and vault flows.

Additional tests:

| Feature | Test                                                                         |
|---------|------------------------------------------------------------------------------|
| FR-16   | Git fixture repo → branch + uncommitted badges; dirty warning before execute |
| FR-20   | Theme toggle swaps stylesheet; Overview readable in both themes              |

Coverage targets from v4 remain project-wide minimums; P1 is additive.

Implementation tasks: [PLAN.md](./PLAN.md).
