# graphify

- **graphify** (`.claude/skills/graphify/SKILL.md`) - any input to knowledge graph. Trigger:
  `/graphify`
  When the user types `/graphify`, use the installed graphify skill or instructions before doing
  anything else.

# JavaFX skills

- **javafx-skills** (`.claude/skills/index.json`) — JavaFX implementation catalog (Java 17+,
  JavaFX 21+). When the task involves JavaFX UI, FXML, CSS, scenes, stages, bindings, controls,
  FX-thread concurrency, packaging, or desktop shell, read `index.json`, then load the matching
  `javafx-*` skills under `.claude/skills/`. Verify APIs against official OpenJFX Javadoc.
