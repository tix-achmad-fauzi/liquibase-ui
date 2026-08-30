# Release QA Checklist — v4

## Scope

This checklist is the release gate for M4 packaging and first-launch onboarding.

## 1. Clean-machine smoke (G5)

Run on each platform:

- Windows x64
- macOS x64
- macOS arm64
- Linux x64

Checklist:

- [ ] Install native package (no preinstalled Java runtime).
- [ ] Launch app and confirm First launch screen appears within 5 seconds.
- [ ] Confirm subtitle: `no drivers, no project - the state every new user starts in.`
- [ ] Click **Rescan drivers** with empty drivers directory and confirm missing-driver guidance.
- [ ] Copy JDBC coordinate snippet and verify clipboard content.
- [ ] Place user-supplied JDBC JAR under `~/.liquibase-ui/drivers`.
- [ ] Click **Rescan drivers** and confirm driver appears in Drivers screen inventory.
- [ ] Click **Open project...** and open a Git repository.
- [ ] Confirm routing switches to Overview after project open.
- [ ] Define environments/connection, run preview, execute first migration.
- [ ] Total elapsed time from launch to first successful migration is `<= 10 minutes`.

Evidence per platform:

- [ ] Timestamped run notes
- [ ] Screenshot(s) of First launch and successful migration
- [ ] Any deviations recorded

## 2. Accessibility gate

- [ ] Tab order: sidebar -> page header actions -> page body -> primary actions.
- [ ] Every nav item is reachable by keyboard and Enter activates it.
- [ ] Dialog focus returns to triggering control after Open project chooser closes.
- [ ] Status/badge chips are not color-only (icon/text + color).
- [ ] High-contrast readability spot-check completed.

## 3. Performance gate

- [ ] Cold start to First launch or Overview: `<= 5 s`.
- [ ] Cross-environment matrix interaction with 500+ rows: no visible freeze > 100 ms.
- [ ] Status refresh with 1,000 changesets: `<= 3 s` excluding network latency.

Record results:

| Scenario | Target | Actual | Pass/Fail |
|---|---:|---:|---|
| Cold start | <= 5 s |  |  |
| Matrix 500+ rows interaction | <= 100 ms freeze |  |  |
| Status refresh 1,000 changesets | <= 3 s |  |  |

## 4. Packaging artifact checks

- [ ] `LICENSE` and `NOTICE` included in shipped package.
- [ ] Checksum file produced for release artifacts.
- [ ] SBOM (`bom.json`/`bom.xml`) produced.
- [ ] JDBC drivers are not bundled in package.
