# Product Requirements Document — liquibase-ui (v7 / Vaadin shared server)

| Field              | Value                                                                  |
|--------------------|------------------------------------------------------------------------|
| **Version**        | docs/v7 — JavaFX → Vaadin 25 shared multi-user server                  |
| **Builds on**      | [docs/v6](../v6/) (and through it v1–v5)                               |
| **Priority**       | P0 for v7                                                              |
| **Last updated**   | 2026-12-08                                                             |
| **Technical spec** | [TECH.md](./TECH.md)                                                   |
| **Plan**           | [PLAN.md](./PLAN.md)                                                   |
| **Decisions**      | [ADR-028](../adr/ADR-028.md), [ADR-029](../adr/ADR-029.md)             |
| **Visual spec**    | [docs/mockups/](../mockups/) (screens 1–10, rendered with Vaadin Aura) |

### Scope

v7 replaces the JavaFX desktop shell in `liquibase-ui-app` with a **Vaadin Flow 25.3.7** web UI
served by **Spring Boot 4.1.x** on **Java 25**. The application becomes a **shared server** used by
several people at once: users log in, ADMINs manage connections, drivers, the shared vault and user
accounts, and OPERATORs preview and execute migrations.

The information architecture stays the same: one shell, the four sidebar groups (Workspace /
Operations / Environment / Setup), the mockup screens and the mockup palette. Unlike earlier
versions, every screen is wired to the **real** core use cases and live databases, not to demo
data.

`liquibase-ui-core`, `-engine`, `-store` and `-cli` keep their responsibilities. Gate, fingerprint,
redaction and execution rules from v1–v6 are unchanged.

---

## 1. Goals

| #  | Goal                                                                                         |
|----|----------------------------------------------------------------------------------------------|
| G1 | One server instance can be used by a team through a browser, with no desktop install         |
| G2 | Access is authenticated and split into two roles (ADMIN, OPERATOR)                           |
| G3 | Every mockup screen shows live data from the project and the target databases                |
| G4 | All v1–v6 safety invariants (preview first, gate, fingerprint, audit, redaction) still hold  |
| G5 | Shipping is simple: one executable Spring Boot JAR                                           |

---

## 2. Functional requirements

Each requirement maps to acceptance criteria in §5. "Route" means a Vaadin `@Route` inside the
single `AppLayout` unless stated otherwise.

### FR-V7-01 — Web runtime

The app runs as a Spring Boot servlet application with embedded Tomcat and serves the Vaadin UI.
It is started with `java -jar`. JavaFX is removed from every module. The default bind is
`127.0.0.1:8080`, configurable through `server.address` and `server.port`. → AC1, AC2

### FR-V7-02 — Authentication and first ADMIN

All routes require a logged-in user except the login route, the first-ADMIN setup route (only
while no user exists) and the health endpoint. On a fresh install the first visitor creates the
initial ADMIN. Passwords are stored as Argon2id hashes only. Repeated failed logins slow down and
eventually lock the account (see TECH §5.4). → AC3, AC4, AC5

### FR-V7-03 — Roles

Two roles:

| Capability                                                             | ADMIN | OPERATOR |
|------------------------------------------------------------------------|:-----:|:--------:|
| Read every screen of an open project (overview, changelogs, audit, …)  |   ✓   |    ✓     |
| Preview and execute (promote, data fixes, rollback, release locks)     |   ✓   |    ✓     |
| Schema tools, changeset authoring, drift detection                     |   ✓   |    ✓     |
| Open / initialize projects inside the workspace root                   |   ✓   |    ✓     |
| Create / edit connections and environments, enter credentials          |   ✓   |    —     |
| Rescan drivers and extensions                                          |   ✓   |    —     |
| Unlock / lock the shared vault                                         |   ✓   |    —     |
| Manage users (create, disable, unlock, reset password, change role)    |   ✓   |    —     |
| Choose own light/dark theme                                            |   ✓   |    ✓     |

OPERATORs are denied ADMIN-only routes and see ADMIN-only controls as absent or read-only. → AC6

### FR-V7-04 — Shared vault

There is one server-wide encrypted vault (`EncryptedSecretStore`). Only an ADMIN can unlock it, in
Settings, after each server start. It locks again after an idle timeout. While it is locked,
operations that need credentials fail with a typed error. Secret values only travel from browser to
server and are never sent back. → AC7

### FR-V7-05 — Shell and navigation

A single `AppLayout` with a `SideNav` per group in registry order, a page header (title, subtitle,
logical-database selector derived from the project descriptor, Schema tools entry, user menu with
logout), the sidebar project card (git branch / dirty badges) and a vault-status footer. → AC8

### FR-V7-06 — Workspace and per-session project

Projects live under one server **workspace root**. A server-side folder picker can only browse and
select folders inside that root, symlink escapes included. Each browser session has its own open
project and selected logical database. Project-scoped routes redirect to First launch when no
project is open. → AC9, AC10

### FR-V7-07 — First launch (mockup 10)

Empty-state steps with copy-to-clipboard, open or initialize a project through the workspace folder
picker, import `liquibase.properties` from inside the project (secrets and unsupported keys are
reported, never imported), asynchronous driver rescan, and recent projects. → AC9

### FR-V7-08 — Connections (mockup 6) and Drivers (mockup 8)

Connections: master-detail with form variants driven by `EngineCapabilities` only. Environments and
the protected flag are managed through `EnvironmentService`. ADMINs enter credentials into the
vault, and the project file stores only `credentialRef`. Test connection (including the SSH tunnel)
runs asynchronously. OPERATORs see connections read-only.
Drivers: grid of drivers and extensions (coordinates, sha256, validity, warnings), ADMIN-only
asynchronous rescan, and the "isolation is not a sandbox" warning is kept. → AC6, AC7

### FR-V7-09 — Overview and Changelogs (mockups 1, 2)

The Overview matrix shows per-environment changeset states from live `DATABASECHANGELOG` data. An
unreachable environment shows UNAVAILABLE without failing the page. Changelogs lists DDL and DML
changesets read-only with gated/free and `extension` badges. → AC11, AC12

### FR-V7-10 — Preview & Execute

One reusable preview/execute panel shows the redacted SQL, the fingerprint and the expiry. Execute
is enabled only after a current preview. Protected environments require the typed connection name.
A dirty Git tree requires confirmation. Execution runs through `ExecutionService` under
`ConnectionOperationLock`, and the audit entry records the logged-in username. A standalone Preview
& Execute route exists as well. → AC13, AC19

### FR-V7-11 — Promote DDL, Data fixes, Rollback (mockups 3, 4, 5)

Promote: gate rows with evidence, approval state, override only with a reason. Data fixes:
multi-select DML with a selection count. Rollback by tag, count or date, blocked when any scoped
row is unsupported. All three embed the FR-V7-10 panel. → AC14, AC15

### FR-V7-12 — Locks (mockup 7)

Inspect and release Liquibase locks per connection, only through Liquibase APIs. Protected
environments require typed confirmation, and every release is audited. → AC16

### FR-V7-13 — Audit log (mockup 9)

Lazy grid of audit events, outcome chips, a detail panel, and redacted CSV (formula-injection safe)
and JSON downloads. → AC17

### FR-V7-14 — Responsiveness

JDBC and Liquibase work never runs on a Vaadin request thread. Results arrive through server push
and progress is visible. → AC18

### FR-V7-15 — Secondary tools

Schema tools (header entry, FR-17), Changeset authoring (FR-18) and Drift detection (FR-19) are
reachable and functional. Their outputs are confined to the project root. → AC20

### FR-V7-16 — Settings, theme and i18n

Settings has three sections: vault (ADMIN), theme (every user) and users (ADMIN). Each user's
light/dark Aura choice is saved on their user record. Colors follow the mockup tokens. All
user-visible strings come from `i18n/messages_en.properties`. → AC21, AC22

### FR-V7-17 — Architecture and safety

`core`, `engine`, `store` and `cli` have no Vaadin, Spring Security or JavaFX dependency. App views
use core services only. All existing safety invariants still hold. → AC23, AC24

---

## 3. Non-goals (v7)

| #      | Non-goal                                                                       | Rationale                                                              |
|--------|--------------------------------------------------------------------------------|------------------------------------------------------------------------|
| NG-V7a | REST / OpenAPI / Spring MVC controllers                                        | The only HTTP surface is the Vaadin app plus `/actuator/health`        |
| NG-V7b | Clustering / multiple server nodes                                             | `InMemoryConnectionOperationLock` and server-wide vault are per-node   |
| NG-V7c | In-app upload of driver or extension JARs                                      | Uploading JARs = arbitrary code execution on the server                |
| NG-V7d | SSO / OIDC / LDAP, more than two roles, per-project permissions                | Local users and two roles are enough for v7; revisit with an ADR       |
| NG-V7e | Git checkout, pull or commit from the UI                                       | Git status stays read-only, as in v5                                   |
| NG-V7f | TLS termination inside the app                                                | A reverse proxy terminates TLS (ADR-029)                               |
| NG-V7g | Native installers (jpackage)                                                   | Withdrawn in favour of an executable JAR (ADR-028)                     |
| NG-V7h | Vault auto-unlock from env var / file                                          | The master password is never stored on the server (ADR-029)            |
| NG-V7i | Locales other than English                                                     | i18n infrastructure only; translations are future work                 |
| NG-V7j | New top-level navigation paradigms (tabs, ribbon, second shell)                | v6 NG8 still applies to the IA (see ADR-028)                           |

## 4. Changes to earlier specs

v7 intentionally overrides these earlier statements. ADR-028 and ADR-029 record why:

1. AGENTS.md "no HTTP server / `WebApplicationType.NONE`", "no web/server mode, no multi-user
   RBAC", "no web UI", and the matching CLAUDE.md lines. Amended in PLAN Task 2.
2. The "keep the JavaFX UI responsive" priority becomes "keep the Vaadin UI responsive: no blocking
   work on request/UI threads".
3. v6 NG8 ("no web-style router"): the IA is unchanged. Only the rendering technology changes,
   and routes map one-to-one onto the existing sidebar destinations (ADR-028).
4. v4 packaging (jpackage installers) is withdrawn. Distribution is an executable JAR.
5. v6 TECH §1.1 `NavDestination.fxmlPath/controllerClass` becomes `viewClass` + `requiredRole`.
6. AGENTS.md ban on Actuator: v7 allows exactly one endpoint, `/actuator/health`, without details.
7. v1 NG2 / v6 §4 "no RBAC": v7 introduces exactly two roles (FR-V7-03).

---

## 5. Acceptance criteria

These criteria are copied verbatim from [PLAN.md](./PLAN.md) → Test plan. PLAN.md also lists how
each one is tested.

- **AC1:** The application starts with `java -jar` as a Spring Boot servlet application serving the
  Vaadin UI on the configured `server.address`/`server.port`, and no module contains JavaFX classes
  or dependencies.
  - Tested in: Task 4, Task 5, Task 30
- **AC2:** The build uses Vaadin 25.3.7, Spring Boot 4.1.x and Java 25 (enforced), and
  `./mvnw clean package` produces a production-mode executable JAR without requiring Node.js.
  - Tested in: Task 3, Task 30
- **AC3:** Every route except login (and setup while no user exists) requires authentication;
  unauthenticated access redirects to the login view.
  - Tested in: Task 9
- **AC4:** On a fresh install the first visitor creates the initial ADMIN; afterwards the setup
  route is denied.
  - Tested in: Task 7, Task 9
- **AC5:** User passwords are stored only as Argon2id hashes and never logged.
  - Tested in: Task 8
- **AC6:** Only ADMIN can edit connections and credentials, rescan drivers, manage the vault and
  manage users; OPERATOR is denied those views and actions.
  - Tested in: Task 9, Task 13, Task 16, Task 17, Task 18
- **AC7:** The vault is shared server-wide and unlocked by an ADMIN; operations needing credentials
  fail with a typed error while it is locked; secret values are never sent to the browser.
  - Tested in: Task 10, Task 18
- **AC8:** The sidebar shows the Workspace, Operations, Environment and Setup groups with
  destinations in registry order inside a single `AppLayout`; Schema tools is reachable from the
  header.
  - Tested in: Task 13
- **AC9:** Without an open project, project-scoped routes redirect to First launch, and projects can
  be opened only inside the configured workspace root.
  - Tested in: Task 14, Task 15
- **AC10:** Each user session has its own open project; two users can work on different projects
  concurrently.
  - Tested in: Task 14
- **AC11:** The Overview matrix shows per-environment changeset states derived from live
  `DATABASECHANGELOG` data.
  - Tested in: Task 12, Task 19
- **AC12:** The Changelogs screen lists DDL and DML changesets read-only.
  - Tested in: Task 20
- **AC13:** Execute is enabled only after previewing the current fingerprinted plan; protected
  environments additionally require the typed connection name; execution runs through
  `ExecutionService` under `ConnectionOperationLock`, and the audit entry records the logged-in
  username.
  - Tested in: Task 11, Task 21
- **AC14:** Promote DDL shows promotion-gate rows and approval state; a blocked gate disables
  Promote unless an override with a reason is given.
  - Tested in: Task 22
- **AC15:** Data fixes previews and runs selected DML changesets; Rollback by tag, count or date is
  blocked when any scoped row is unsupported.
  - Tested in: Task 23, Task 24
- **AC16:** Locks can be inspected and released only through Liquibase, with typed confirmation on
  protected environments.
  - Tested in: Task 12, Task 25
- **AC17:** The Audit log lists events and exports CSV (formula-injection safe) and JSON, both
  redacted.
  - Tested in: Task 26
- **AC18:** JDBC and Liquibase work never runs on a Vaadin request thread; results arrive via server
  push and the UI stays interactive with visible progress.
  - Tested in: Task 14, Task 21
- **AC19:** A dirty Git working tree requires confirmation in a dialog before any execute.
  - Tested in: Task 14, Task 21
- **AC20:** Schema tools, Changeset authoring and Drift detection are reachable and functional, and
  their outputs are confined to the project root.
  - Tested in: Task 27, Task 28, Task 29
- **AC21:** Each user can switch between light and dark Aura themes, the choice persists, and colors
  follow the mockup design tokens.
  - Tested in: Task 5, Task 18
- **AC22:** All user-visible strings come from `i18n/messages_en.properties` through the
  `I18NProvider`.
  - Tested in: Task 5, Tasks 15–29
- **AC23:** `core`, `engine`, `store` and `cli` have no Vaadin, Spring Security or JavaFX
  dependencies, and app views do not import Liquibase, JDBC, H2, engine or store types.
  - Tested in: Task 31
- **AC24:** Existing safety invariants hold: no drop-all, no direct writes to tracking tables, no
  bundled drivers, isolated `Driver.connect()`, redaction of secrets.
  - Tested in: Task 10, Task 11, Task 12, Task 31

---

## 6. Open items carried into implementation

None blocking. Decisions on PLAN open questions 1–8 are recorded in [TECH.md §15](./TECH.md).
