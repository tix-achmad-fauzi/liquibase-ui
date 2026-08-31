# Contributing to liquibase-ui

## Development setup

1. Install Java 25.
2. Clone the repository.
3. Run:

```text
./mvnw test
```

## Contribution flow

1. Open an issue describing the change.
2. Create a focused branch for one logical change.
3. Add or update tests for production logic changes.
4. Keep changes aligned with `AGENTS.md` architecture and safety rules.
5. Open a pull request using the PR template.

## Requirements for pull requests

- Keep secrets out of source, logs, and docs.
- Do not bundle JDBC drivers into distributions.
- Keep UI strings in resource bundles.
- For persistent UI changes, update the relevant PNG under `docs/mockups/`; if a mockup update is intentionally skipped, link the ADR that approves the exception.
- Ensure tests pass locally before review.

## Code style and architecture

- Java 25, 2-space indentation.
- Constructor injection only.
- `core` must not depend on `app`, `engine`, or `store`.
- JavaFX controllers remain thin orchestration layers.

## Reporting security issues

Please do not open public issues for security vulnerabilities. Contact maintainers privately first.
