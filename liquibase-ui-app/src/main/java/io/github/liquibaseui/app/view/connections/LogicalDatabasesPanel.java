package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Logical databases of the open project: a name plus its DDL (and optional DML) changelog root,
 * relative to the project root. Every connection belongs to one, and an initialized project has
 * none, so ADMINs add and rename them here (Task 17 decision, TECH §15). The view checks that the
 * paths stay inside the project root before saving.
 */
class LogicalDatabasesPanel extends Composite<Panel> {

  private final boolean editable;
  private final Consumer<LogicalDatabase> onSave;
  private final Grid<LogicalDatabase> grid = new Grid<>();

  LogicalDatabasesPanel(boolean editable, Consumer<LogicalDatabase> onSave) {
    this.editable = editable;
    this.onSave = onSave;
    Panel card = getContent();
    card.setId("logical-databases-panel");
    card.setTitle(getTranslation("connections.logicalDatabases.title"));
    grid.setId("logical-database-grid");
    grid.setAllRowsVisible(true);
    grid.setEmptyStateText(getTranslation("connections.logicalDatabases.empty"));
    grid.addColumn(LogicalDatabase::name).setKey("name").setHeader(getTranslation("connections.logicalDatabases.name"));
    grid.addColumn(database -> display(database.changelogs().ddlRoot())).setKey("ddl")
        .setHeader(getTranslation("connections.logicalDatabases.ddl"));
    grid.addColumn(database -> database.changelogs().dmlRootOptional().map(LogicalDatabasesPanel::display)
            .orElseGet(() -> getTranslation("connections.none")))
        .setKey("dml").setHeader(getTranslation("connections.logicalDatabases.dml"));
    if (editable) {
      grid.addComponentColumn(database -> {
        Button edit = new Button(getTranslation("connections.edit"), event -> openDialog(database));
        edit.setId("logical-database-edit-" + database.name());
        edit.addThemeVariants(ButtonVariant.AURA_TERTIARY);
        return edit;
      }).setKey("actions").setAutoWidth(true).setFlexGrow(0);
      Button add = new Button(getTranslation("connections.logicalDatabases.add"), event -> openDialog(null));
      add.setId("logical-database-add");
      card.setActions(add);
    }
    grid.addClassName("lbui-table");
    card.add(grid);
  }

  void show(List<LogicalDatabase> logicalDatabases) {
    grid.setItems(logicalDatabases);
  }

  /** Opens the add ({@code existing == null}) or rename dialog. */
  void openDialog(LogicalDatabase existing) {
    if (!editable) {
      return;
    }
    Dialog dialog = new Dialog();
    dialog.setId("logical-database-dialog");
    dialog.setHeaderTitle(getTranslation(existing == null
        ? "connections.logicalDatabases.addTitle"
        : "connections.logicalDatabases.editTitle"));
    TextField name = new TextField(getTranslation("connections.logicalDatabases.name"));
    name.setId("logical-database-name");
    TextField ddl = new TextField(getTranslation("connections.logicalDatabases.ddl"));
    ddl.setId("logical-database-ddl");
    ddl.setHelperText(getTranslation("connections.logicalDatabases.path.helper"));
    TextField dml = new TextField(getTranslation("connections.logicalDatabases.dml"));
    dml.setId("logical-database-dml");
    if (existing != null) {
      name.setValue(existing.name());
      ddl.setValue(display(existing.changelogs().ddlRoot()));
      dml.setValue(existing.changelogs().dmlRootOptional().map(LogicalDatabasesPanel::display).orElse(""));
    } else {
      ddl.setValue("db/changelog.yaml");
    }
    Button save = new Button(getTranslation("connections.form.save"), event ->
        edited(existing, name, ddl, dml).ifPresent(database -> {
          dialog.close();
          onSave.accept(database);
        }));
    save.setId("logical-database-save");
    save.addThemeVariants(ButtonVariant.AURA_PRIMARY);
    Button cancel = new Button(getTranslation("connections.cancel"), event -> dialog.close());
    dialog.add(name, ddl, dml);
    dialog.getFooter().add(cancel, save);
    dialog.open();
  }

  private Optional<LogicalDatabase> edited(LogicalDatabase existing, TextField name, TextField ddl, TextField dml) {
    String trimmedName = name.getValue().trim();
    name.setInvalid(trimmedName.isEmpty());
    name.setErrorMessage(getTranslation("connections.form.required"));
    Optional<Path> ddlPath = relative(ddl, true);
    Optional<Path> dmlPath = relative(dml, false);
    boolean same = ddlPath.isPresent() && ddlPath.equals(dmlPath);
    if (same) {
      dml.setInvalid(true);
      dml.setErrorMessage(getTranslation("connections.logicalDatabases.path.same"));
    }
    if (trimmedName.isEmpty() || ddl.isInvalid() || dml.isInvalid()) {
      return Optional.empty();
    }
    return Optional.of(new LogicalDatabase(
        existing == null ? LogicalDatabaseId.random() : existing.id(),
        trimmedName,
        new ChangelogRoots(ddlPath.orElseThrow(), dmlPath.orElse(null))));
  }

  /** A relative, normalized path without {@code ..}; marks the field invalid otherwise. */
  private Optional<Path> relative(TextField field, boolean required) {
    String value = field.getValue().trim();
    field.setInvalid(false);
    if (value.isEmpty()) {
      field.setInvalid(required);
      field.setErrorMessage(getTranslation("connections.form.required"));
      return Optional.empty();
    }
    try {
      Path path = Path.of(value).normalize();
      if (path.isAbsolute() || path.startsWith("..") || path.toString().isEmpty()) {
        throw new InvalidPathException(value, "not inside the project");
      }
      return Optional.of(path);
    } catch (InvalidPathException exception) {
      field.setInvalid(true);
      field.setErrorMessage(getTranslation("connections.logicalDatabases.path.invalid"));
      return Optional.empty();
    }
  }

  private static String display(Path path) {
    return path.toString().replace('\\', '/');
  }
}
