# Architecture Decision Records

This directory holds ADRs for liquibase-ui. Any change to an accepted default in a versioned
`TECH.md` (see **Decisions still open** / **Open Decisions** sections) requires an ADR here before
implementation proceeds.

## Proposed ADRs (from TECH Appendix C)

1. **ADR-001** — Promotion boundary command (`update-count` versus changelog-defined tag).
2. **ADR-002** — Driver/extension classloader delegation and lifecycle.
3. **ADR-003** — Master-password vault versus native OS keychains.
4. **ADR-004** — Pinned Liquibase and MongoDB extension compatibility policy.
5. **ADR-005** — Audit event model and optional hash chaining.
6. **ADR-006** — JPMS/classpath strategy for packaged runtime.

## Implemented in v1

- [ADR-002](./ADR-002.md) — Driver classloader delegation and lifecycle.
- [ADR-003](./ADR-003.md) — Master-password vault versus native keychains.
- [ADR-004](./ADR-004.md) — Pinned Liquibase compatibility policy.

## Format

Use numbered files: `0001-promotion-boundary.md`, `0002-driver-classloader.md`, etc. Each ADR
should include status, context, decision, and consequences.
