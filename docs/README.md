# liquibase-ui documentation

Versioned product and technical specifications for implementation milestones.

## Version index

| Directory   | Milestone | Scope                                                    | Requirements                      |
|-------------|-----------|----------------------------------------------------------|-----------------------------------|
| [v1](./v1/) | M0 + M1   | Spike, single environment, relational engines            | FR-01, FR-03–FR-07, FR-12         |
| [v2](./v2/) | M2        | Multi-environment, promotion gate, DML, matrix, audit UI | FR-02, FR-08, FR-09, FR-11, FR-13 |
| [v3](./v3/) | M3        | MongoDB, rollback, lock management                       | FR-10, FR-14                      |
| [v4](./v4/) | M4        | Packaging, CI release, public v1 ship                    | FR-15                             |
| [v5](./v5/) | Post-v1   | P1 nice-to-haves                                         | FR-16–FR-22                       |
| [v6](./v6/) | Future    | P2 architecture constraints                              | FR-23–FR-27                       |

Each directory contains a self-contained `PRD.md` and `TECH.md` pair. Later versions **build on**
earlier ones and include an **Inherited** section with cross-cutting constraints so you do not need
to re-read the full series.

## Current implementation target

Start with **[docs/v1](./v1/)** (M0 spike + M1 single environment).

## Build and test (current scaffold)

The repository now includes a Maven multi-module scaffold:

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
/vibe-plan docs/v1
/vibe-build docs/v1
/vibe-validate docs/v1
/generate-test-cases docs/v1 path/to/SourceClass.java
```

Each command reads `PRD.md` and `TECH.md` from the given directory.

## Architecture decisions

Record decisions that change defaults in [docs/adr/](./adr/). See [TECH.md](./v1/TECH.md) Appendix C
for proposed ADR topics.

## Root stubs

[PRD.md](PRD.md) and [TECH.md](TECH.md) at the repository root are indexes only. The
authoritative requirement text lives under `docs/vN/`.
