# Running liquibase-ui

liquibase-ui is an unofficial community-built web UI for Liquibase Open Source. It runs as one
shared server: people sign in from a browser, ADMINs manage connections, drivers, the vault and
user accounts, and OPERATORs preview and run migrations.

## Requirements

- Java 25.
- A workspace folder that holds the project checkouts (see below). It must exist before the
  server starts.

## Start

```text
mkdir -p ~/liquibase-ui-workspace
java -jar liquibase-ui-<version>.jar
```

Open <http://127.0.0.1:8080>. On a fresh install the first visitor is sent to the setup page
and creates the initial ADMIN account. After that, setup is closed and everyone signs in.
Then an ADMIN unlocks the shared vault on the Settings screen. Operations that need database
credentials fail until the vault is unlocked.

## Settings

Pass a setting as a command-line argument (`--key=value`), as an environment variable
(`LIQUIBASE_UI_WORKSPACE_ROOT`, `SERVER_PORT`, …) or in an `application.yaml` next to the JAR.

| Setting                       | Default                      | Meaning                                              |
|-------------------------------|------------------------------|------------------------------------------------------|
| `server.address`              | `127.0.0.1`                  | Interface the server listens on                      |
| `server.port`                 | `8080`                       | HTTP port                                            |
| `liquibase-ui.data-dir`       | `~/.liquibase-ui`            | Server data: drivers, vault, users, audit, logs      |
| `liquibase-ui.workspace-root` | `~/liquibase-ui-workspace`   | The only folder projects can be opened from          |
| `liquibase-ui.vault-idle-timeout` | `15m`                    | The vault locks again after this much inactivity     |

Example:

```text
java -jar liquibase-ui-<version>.jar --server.port=9090 --liquibase-ui.workspace-root=/srv/liquibase/projects
```

## Network access

By default the server listens only on `127.0.0.1`. To let others reach it, put it behind a
reverse proxy that terminates TLS, and then:

- set `server.address` to an address the proxy can reach;
- make the proxy pass WebSocket upgrades (the UI receives results through server push; it falls
  back to long polling when WebSockets are blocked);
- set `server.servlet.session.cookie.secure=true` so the session cookie is sent only over HTTPS.

The server reads the proxy's `X-Forwarded-*` headers. Do not expose it directly to an untrusted
network.

`/actuator/health` reports `"status":"UP"` without signing in (no details), for load balancers and
monitoring. No other HTTP endpoint is served besides the UI.

## Data folder

`liquibase-ui.data-dir` is created on first start, readable only by the user that runs the
server. It holds:

| Path           | Contents                                                        |
|----------------|-----------------------------------------------------------------|
| `drivers/`     | JDBC driver JARs                                                |
| `extensions/`  | Liquibase extension JARs                                        |
| `vault.enc`    | The encrypted vault with the database passwords                 |
| `users.mv.db`  | User accounts (passwords stored only as Argon2id hashes)         |
| `audit.mv.db`  | The audit log                                                   |
| `logs/`        | Server logs, rolled daily                                       |

Back the folder up as a whole. Losing the vault password makes the stored credentials
unrecoverable.

## JDBC drivers and extensions

No JDBC drivers for user databases are included. Copy the driver JARs you need into
`<data-dir>/drivers/` (and Liquibase extensions into `<data-dir>/extensions/`), then an ADMIN
clicks "Rescan directories" on the Drivers screen. There is no upload in the UI on purpose: a driver JAR is
code that runs inside the server, so only install JARs you trust.

## Projects

Each project is a folder (usually a Git checkout) inside the workspace root. Clone and pull
repositories outside the app; liquibase-ui only reads the Git status. Each signed-in user picks
their own open project on the First launch screen.

### One repository for the whole workspace

The workspace root can itself be one Git repository, with one folder per project (each with its
own `liquibase-ui.yaml`). This keeps the migrations for every database in one place:

```text
liquibase-ui-workspace/      <- Git repository
├── order/       liquibase-ui.yaml, ddl/, dml/
├── account/     liquibase-ui.yaml, ddl/, dml/
└── inventory/   liquibase-ui.yaml, ddl/, dml/
```

- Remove any `.git` folder inside the project folders. liquibase-ui uses the nearest `.git`
  above the project, so a nested one takes precedence over the workspace repository.
- The uncommitted badge and the confirmation before execute count only changes inside the open
  project's folder.
- All projects share one branch. Switching the branch switches every project.
- Review and pull stay outside the app. For example, open pull requests against the workspace
  repository (with CODEOWNERS per folder), then run `git pull` in the workspace root on the server.
