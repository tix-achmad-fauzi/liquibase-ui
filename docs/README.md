# liquibase-ui documentation

Versioned product and technical specifications for implementation milestones.

## Version index

| Directory   | Milestone | Scope                                                    | Requirements                      |
|-------------|-----------|----------------------------------------------------------|-----------------------------------|
| [v1](./v1/) | M0 + M1   | Spike, single environment, relational engines            | FR-01, FR-03–FR-07, FR-12         |
| [v2](./v2/) | M2        | Multi-environment, promotion gate, DML, matrix, audit UI | FR-02, FR-08, FR-09, FR-11, FR-13 |
| [v3](./v3/) | M3        | Mockup UI (screens 1–9), MongoDB, rollback, locks        | FR-UI-01–03, FR-10, FR-14         |
| [v4](./v4/) | M4        | First launch (mockup 10), packaging, public v1 ship      | FR-15, FR-UI-04–05                |
| [v5](./v5/) | Post-v1   | P1 nice-to-haves (git badges, dark theme, …)             | FR-16–FR-22                       |
| [v6](./v6/) | Future    | P2 architecture constraints                              | FR-23–FR-27                       |

Each directory contains **`PRD.md`**, **`TECH.md`**, and (from v3 onward) **`PLAN.md`**. Later
versions **build on** earlier ones and include an **Inherited** section with cross-cutting
constraints so you do not need to re-read the full series.

## Visual contract (mockups)

Desktop UI layout and styling are defined by PNG mockups in **[docs/mockups/](./mockups/)**:

| File                 | Screen                 |
|----------------------|------------------------|
| `1.overview.png`     | Environment overview   |
| `2.changelogs.png`   | Changelogs             |
| `3.promote-ddl.png`  | Promote DDL            |
| `4.data-fixes.png`   | Data fixes (DML)       |
| `5.rollback.png`     | Rollback               |
| `6.connections.png`  | Connections            |
| `7.locks.png`        | Locks                  |
| `8.drivers.png`      | Drivers and extensions |
| `9.auditlog.png`     | Audit log              |
| `10.firstlaunch.png` | First launch           |

v3–v6 PRDs reference these files as the canonical visual spec. Implementation tasks live in each
version's `PLAN.md`. Mockup PNGs may be gitignored locally; keep them in `docs/mockups/` for
design review.

## Current implementation target

**[docs/v3](./v3/)** — retrofit the JavaFX shell to mockups 1–9, plus MongoDB, rollback, and locks.
First launch (mockup 10) ships in **[docs/v4](./v4/)**.

v1/v2 domain logic is largely complete; UI fidelity is tracked from v3 onward.

## Build and test (current scaffold)

The repository includes a Maven multi-module scaffold:

- `liquibase-ui-core`
- `liquibase-ui-engine`
- `liquibase-ui-store`
- `liquibase-ui-app`
- `liquibase-ui-dist`

Run from repo root:

```text
./mvnw -DskipTests validate
./mvnw test
```

## Using with vibe commands

Point vibe commands at a version directory instead of the repo root:

```text
/vibe-plan docs/v3
/vibe-build docs/v3
/vibe-validate docs/v3
/generate-test-cases docs/v3 path/to/SourceClass.java
```

Each command reads `PRD.md` and `TECH.md` from the given directory. Use `PLAN.md` for the
implementation checklist.

## Architecture decisions

Record decisions that change defaults in [docs/adr/](./adr/). See [TECH.md](./v1/TECH.md) Appendix C
for proposed ADR topics.

## Root stubs

[PRD.md](PRD.md) and [TECH.md](TECH.md) at the repository root are indexes only. The
authoritative requirement text lives under `docs/vN/`.
