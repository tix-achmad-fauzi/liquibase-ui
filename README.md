<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/logo-dark.svg">
    <img src="docs/brand/logo.svg" alt="liquibase-ui" height="48">
  </picture>
</p>

<p align="center">
  A web UI for Liquibase Open Source, run as a shared server for your team.
</p>

---

liquibase-ui puts Liquibase changelogs, environments and migrations behind one browser UI. People
sign in, open a Git-backed changelog project from the server's workspace, preview the exact SQL,
and run it with safety gates. Liquibase stays the executor and the source of truth for what has
been deployed.

> **Status:** pre-release (`0.1.0-SNAPSHOT`). The UI is moving from a JavaFX desktop app to a
> Vaadin web server (milestone [v7](docs/v7/)). Expect rough edges.
>
> liquibase-ui is an unofficial community project. It is not made or endorsed by Liquibase Inc.
> Liquibase is a trademark of Liquibase Inc.

## Features

- **Environment overview.** A matrix of changesets against environments shows what is deployed
  where.
- **Preview before every change.** DDL and DML run only after a confirmed preview of the current
  plan.
- **Promotion gates.** Promote DDL from one environment to the next only when the earlier ones are
  in the expected state, with an audited override.
- **Data fixes, rollback, locks and drift detection.** Each has its own screen, and each goes
  through Liquibase's own APIs.
- **Changeset authoring and schema tools.** Generate changeset ids, diff two schemas, and generate
  a changelog from an existing database.
- **Shared server with roles.** Local accounts with form login and two roles: `ADMIN` manages
  connections, drivers, the vault and users, and `OPERATOR` previews and runs migrations.
- **Secrets stay on the server.** Database passwords live in an encrypted vault that an ADMIN
  unlocks. Project files hold no secrets and never reach the browser.
- **Audit log.** Every execution is recorded and can be exported.
- **Light and dark themes**, chosen per user.

Supported engines: PostgreSQL, MySQL, MariaDB, Oracle, SQL Server, SQLite, H2, CockroachDB and
MongoDB. You supply the JDBC drivers and Liquibase extensions yourself.

<p align="center">
  <img src="docs/mockups/1.overview.png" alt="Design mockup of the environment overview screen" width="800">
  <br>
  <em>Design mockup of the environment overview. The current Vaadin UI may differ.</em>
</p>

<p align="center">
  <img src="docs/mockups/3.promote-ddl.png" alt="Design mockup of the Promote DDL screen" width="800">
  <br>
  <em>Design mockup of the Promote DDL screen.</em>
</p>

## Quick start

You need **Java 25**. The build uses the Maven Wrapper, so you don't need Maven or Node.

```text
git clone https://github.com/wissensalt/liquibase-ui.git
cd liquibase-ui
./mvnw clean package -DskipTests
mkdir -p ~/liquibase-ui-workspace
java -jar liquibase-ui-dist/target/dist/liquibase-ui-0.1.0-SNAPSHOT.jar
```

Open <http://127.0.0.1:8080>. Then:

1. **Create the first administrator.** On a fresh install the first visitor is sent to a setup
   page. After the first account exists, setup closes and everyone signs in.
2. **Add JDBC drivers.** Copy driver JARs into `~/.liquibase-ui/drivers/` (and Liquibase
   extensions into `~/.liquibase-ui/extensions/`), then click **Rescan directories** on the
   Drivers screen. The app has no upload button on purpose, because a driver JAR is code that runs
   inside the server.
3. **Unlock the vault.** An ADMIN unlocks it on the Settings screen. Anything that needs database
   credentials fails until it is unlocked.
4. **Open a project.** Put a changelog project (usually a Git checkout) inside the workspace root
   and open it on the First launch screen. Its settings live in a secret-free
   `liquibase-ui.yaml` at the project root.

## Configuration

Pass settings as command-line arguments (`--key=value`), environment variables
(`LIQUIBASE_UI_WORKSPACE_ROOT`, `SERVER_PORT`, …) or an `application.yaml` next to the JAR.

| Setting                           | Default                    | Meaning                                         |
|-----------------------------------|----------------------------|-------------------------------------------------|
| `server.address`                  | `127.0.0.1`                | Interface the server listens on                 |
| `server.port`                     | `8080`                     | HTTP port                                       |
| `liquibase-ui.data-dir`           | `~/.liquibase-ui`          | Drivers, extensions, vault, users, audit, logs  |
| `liquibase-ui.workspace-root`     | `~/liquibase-ui-workspace` | The only folder projects can be opened from     |
| `liquibase-ui.vault-idle-timeout` | `15m`                      | The vault locks again after this much idle time |

By default the server listens only on localhost. To share it with your team, put it behind a
reverse proxy that terminates TLS and passes WebSocket upgrades, and set
`server.servlet.session.cookie.secure=true`. Do not expose it directly to an untrusted network.
`/actuator/health` answers without sign-in for load balancers. The server has no other HTTP
endpoints besides the UI.

[`liquibase-ui-dist/src/main/dist/README-run.md`](liquibase-ui-dist/src/main/dist/README-run.md)
covers running the server in more detail: the data folder, backups, and one Git repository for a
whole workspace.

## Safety model

liquibase-ui is built to prevent unintended database changes. A few rules are product
invariants:

- No `drop-all`, and no direct writes to `DATABASECHANGELOG` or `DATABASECHANGELOGLOCK`.
- No change runs without a confirmed preview of the current plan.
- Mutating operations are serialized per connection.
- Passwords are redacted from logs, previews, audit exports and copied SQL.
- User passwords are stored only as Argon2id hashes.
- Roles are checked on the server. A hidden button is never the only protection.

Driver classloader isolation is not a sandbox. Only install driver and extension JARs you trust.

## Project layout

| Module               | Purpose                                                                     |
|----------------------|-----------------------------------------------------------------------------|
| `liquibase-ui-core`   | Domain model, ports and use-case services. No framework dependencies.      |
| `liquibase-ui-engine` | Liquibase and JDBC adapters, isolated driver classloaders, Git, SSH tunnels. |
| `liquibase-ui-store`  | Project YAML, encrypted vault, H2 audit and user stores.                   |
| `liquibase-ui-app`    | Vaadin Flow UI, Spring Boot wiring, Spring Security, i18n and styles.      |
| `liquibase-ui-cli`    | Headless CLI over the core services (early stage).                         |
| `liquibase-ui-dist`   | Assembles the executable JAR with LICENSE, NOTICE and the run guide.       |

Tech stack: Java 25, Spring Boot 4.1, Vaadin Flow 25.3 (Aura theme), Liquibase OSS 4.x and H2.

## Development

```text
./mvnw test                            # all modules
./mvnw -pl liquibase-ui-app -am test   # the app and the modules it depends on
./mvnw clean package                   # full build, including the Vaadin production bundle
```

The engine's Testcontainers tests need Docker. UI tests are browserless Vaadin unit tests.

For day-to-day UI work, use the Vaadin dev loop instead of `spring-boot:run`. It hot-swaps your
edits into the running app:

```text
liquibase-ui-app/.vaadin/vaadin-dev start
liquibase-ui-app/.vaadin/vaadin-dev apply
```

By default `start` uses your real `~/.liquibase-ui` and `~/liquibase-ui-workspace` folders. See
[`liquibase-ui-app/AGENTS.md`](liquibase-ui-app/AGENTS.md) for how to point it at throwaway
directories.

Specs are versioned under [`docs/`](docs/README.md): each milestone has a `PRD.md`, a `TECH.md`
and a `PLAN.md`, and architecture decisions are recorded in [`docs/adr/`](docs/adr/).
[`AGENTS.md`](AGENTS.md) holds the architecture and coding conventions, for people and AI agents
alike. Brand assets are in [`docs/brand/`](docs/brand/).

## Contributing

Contributions are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) and the
[Code of Conduct](CODE_OF_CONDUCT.md) first. Please report security issues privately to the
maintainers instead of opening a public issue.

## License

[Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for attribution and trademark notices.
