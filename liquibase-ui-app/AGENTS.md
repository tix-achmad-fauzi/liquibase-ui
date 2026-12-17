# AGENTS.md: liquibase-ui-app

How to run and edit this module. Product, safety and style rules are in the root
[AGENTS.md](../AGENTS.md), which wins on any conflict.

## Vaadin dev loop

Before the first edit to Java, CSS or resources here, read the dev-loop skill:
`.claude/skills/vaadin-devloop/SKILL.md` (Claude Code) or
`.agents/skills/vaadin-devloop/SKILL.md` (other agents). `reference.md` is only in the latter.

From the repository root:

```text
liquibase-ui-app/.vaadin/vaadin-dev status    # run first; names the modules in the loop
liquibase-ui-app/.vaadin/vaadin-dev start     # blocks until the app serves or fails
liquibase-ui-app/.vaadin/vaadin-dev apply     # once per batch; exit 0 live, 1 failed, 4 superseded
liquibase-ui-app/.vaadin/vaadin-dev restart   # after editing a dependency, route or startup config
liquibase-ui-app/.vaadin/vaadin-dev stop
```

- The daemon owns the app and port 8080. Do not also use `spring-boot:run` or an IDE run
  configuration.
- `app`, `core`, `engine` and `store` edits are all in the loop. `liquibase-ui-cli` and
  `liquibase-ui-dist` are not; build those with Maven.
- `apply` is the per-edit check. Before reporting done, run
  `./mvnw -pl liquibase-ui-app -am test` once from the root.
- `Stable` with an `app log:` line under it is a failure; read `target/devloop/app.log`.
- On a stock JDK (Zulu, GraalVM) added or removed methods and fields restart the app, about 8 s.
  A JetBrains Runtime 25 hot-swaps them in ordinary classes.
- Browser tools are for when the user asks (root CLAUDE.md §8). Otherwise verify visual changes
  with browserless UI tests and say the page was not viewed.

### Data safety

By default `start` uses the real `~/.liquibase-ui` and `~/liquibase-ui-workspace`. For throwaway
work, point it at empty directories. The flags persist until the next `--jvm-args` or `shutdown`.

```text
liquibase-ui-app/.vaadin/vaadin-dev start --jvm-args "-Dliquibase-ui.data-dir=<tmp>/data -Dliquibase-ui.workspace-root=<tmp>/workspace"
```

### Generated files

`.vaadin/vaadin-dev*` and both `vaadin-devloop` skill folders are generated and committed. Do not
edit them; they are overwritten. After changing `vaadin.version`, regenerate from this directory:

```text
../mvnw vaadin:install-dev-cli
```

## Vaadin documentation

Use the `vaadin` MCP server (root `.mcp.json`) to check APIs against the `vaadin.version` in the
parent POM. Without it, use vaadin.com/docs.
