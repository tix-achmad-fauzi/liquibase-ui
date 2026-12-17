# graphify

- **graphify** (`.claude/skills/graphify/SKILL.md`) - any input to knowledge graph. Trigger:
  `/graphify`
  When the user types `/graphify`, use the installed graphify skill or instructions before doing
  anything else.

# Vaadin skills

- **vaadin-skills** — liquibase-ui is a Vaadin Flow 25.3.7 shared server (Aura theme, Spring Boot
  4.1, Spring Security). When the task involves the UI (views, routes, `AppLayout`, components,
  grids, forms, push/`UI.access`, theme, i18n, login/roles, UI tests), load the matching skills under
  `.claude/skills/` as mapped in [CLAUDE.md §3](../CLAUDE.md): `views-and-navigation`,
  `vaadin-layouts`, `reusable-components`, `responsive-layouts`, `data-providers`,
  `forms-and-validation`, `signals`, `i18n-localization`, `theming`, `vaadin-aura-design-system`,
  `security`, `ui-unit-testing`. Verify APIs against the official Vaadin 25 documentation.
- No REST/MVC controllers; Actuator `/actuator/health` only.
- The `javafx-*` skills and `index.json` are legacy (history only); do not use them for new work.
