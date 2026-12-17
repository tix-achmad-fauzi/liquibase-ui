package io.github.liquibaseui.app.view.firstlaunch;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.value.ValueChangeMode;
import io.github.liquibaseui.core.domain.project.ChangelogFormat;
import io.github.liquibaseui.core.domain.project.ProjectScaffold;
import io.github.liquibaseui.core.error.CoreException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Collects the four mandatory inputs of a new project (docs/v10/PLAN.md): directory name, logical
 * database name, changeset author and changelog format, and previews the files that will be
 * created. It does not call services: on Create it hands a {@link ProjectScaffold} to the callback
 * and stays open, so the caller can close it on success or show a typed error with
 * {@link #showNameError(String)}.
 *
 * <p>Field rules are not repeated here: each validator asks {@link ProjectScaffold} itself, so the
 * dialog and the core cannot drift apart. The server re-checks on Create either way.
 */
class NewProjectDialog extends Dialog {

  static final String DEFAULT_DATABASE = "main";

  /** Valid stand-ins, so one field at a time can be checked by the {@link ProjectScaffold} rules. */
  private static final String OK_NAME = "project";
  private static final String OK_DATABASE = DEFAULT_DATABASE;
  private static final String OK_AUTHOR = "author";

  final TextField name = new TextField();
  final TextField database = new TextField();
  final TextField author = new TextField();
  final Select<ChangelogFormat> format = new Select<>();
  final UnorderedList files = new UnorderedList();
  final Button create = new Button();
  private final Button cancel = new Button();

  private final Binder<Draft> binder = new Binder<>();
  private final Draft draft;
  private final Consumer<ProjectScaffold> onCreate;

  NewProjectDialog(String defaultAuthor, Consumer<ProjectScaffold> onCreate) {
    this.onCreate = Objects.requireNonNull(onCreate, "onCreate is required");
    this.draft = new Draft(defaultAuthor == null ? "" : defaultAuthor);
    setId("new-project-dialog");
    setHeaderTitle(getTranslation("firstlaunch.newProject.header"));
    setWidth("min(36rem, 90vw)");

    configureFields();
    bindFields();

    FormLayout form = new FormLayout(name, database, author, format);
    form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));
    files.setId("new-project-files");
    add(form, new H4(getTranslation("firstlaunch.newProject.files.title")), files);

    cancel.setId("new-project-cancel");
    cancel.setText(getTranslation("firstlaunch.newProject.cancel"));
    cancel.addThemeVariants(ButtonVariant.AURA_TERTIARY);
    cancel.addClickListener(event -> close());
    create.setId("new-project-create");
    create.setText(getTranslation("firstlaunch.newProject.create"));
    create.addThemeVariants(ButtonVariant.AURA_PRIMARY);
    create.addClickListener(event -> submit());
    getFooter().add(cancel, create);

    binder.readBean(draft);
    binder.addStatusChangeListener(event -> create.setEnabled(binder.isValid()));
    name.addValueChangeListener(event -> refreshFiles());
    format.addValueChangeListener(event -> refreshFiles());
    refreshFiles();
    create.setEnabled(binder.isValid());
  }

  /** Shows a typed error under the directory name field (the dialog stays open). */
  void showNameError(String message) {
    name.setInvalid(true);
    name.setErrorMessage(message);
  }

  private void configureFields() {
    name.setId("new-project-name");
    name.setLabel(getTranslation("firstlaunch.newProject.name"));
    name.setHelperText(getTranslation("firstlaunch.newProject.name.helper"));
    name.setValueChangeMode(ValueChangeMode.EAGER);

    database.setId("new-project-database");
    database.setLabel(getTranslation("firstlaunch.newProject.database"));
    database.setHelperText(getTranslation("firstlaunch.newProject.database.helper"));
    database.setValueChangeMode(ValueChangeMode.EAGER);

    author.setId("new-project-author");
    author.setLabel(getTranslation("firstlaunch.newProject.author"));
    author.setHelperText(getTranslation("firstlaunch.newProject.author.helper"));
    author.setValueChangeMode(ValueChangeMode.EAGER);

    format.setId("new-project-format");
    format.setLabel(getTranslation("firstlaunch.newProject.format"));
    format.setHelperText(getTranslation("firstlaunch.newProject.format.helper"));
    format.setItems(ChangelogFormat.values());
    format.setItemLabelGenerator(value -> getTranslation("firstlaunch.newProject.format." + value.name()));
    format.setEmptySelectionAllowed(false);
  }

  private void bindFields() {
    binder.forField(name)
        .asRequired(getTranslation("firstlaunch.newProject.name.required"))
        .withValidator(value -> accepts(() -> new ProjectScaffold(value, OK_DATABASE, OK_AUTHOR, ChangelogFormat.YAML)),
            getTranslation("firstlaunch.newProject.name.invalid"))
        .bind(Draft::getName, Draft::setName);
    binder.forField(database)
        .asRequired(getTranslation("firstlaunch.newProject.database.required"))
        .withValidator(value -> accepts(() -> new ProjectScaffold(OK_NAME, value, OK_AUTHOR, ChangelogFormat.YAML)),
            getTranslation("firstlaunch.newProject.database.invalid"))
        .bind(Draft::getDatabase, Draft::setDatabase);
    binder.forField(author)
        .asRequired(getTranslation("firstlaunch.newProject.author.required"))
        .withValidator(value -> accepts(() -> new ProjectScaffold(OK_NAME, OK_DATABASE, value, ChangelogFormat.YAML)),
            getTranslation("firstlaunch.newProject.author.invalid"))
        .bind(Draft::getAuthor, Draft::setAuthor);
    binder.forField(format)
        .asRequired(getTranslation("firstlaunch.newProject.format.required"))
        .bind(Draft::getFormat, Draft::setFormat);
  }

  private static boolean accepts(Supplier<ProjectScaffold> candidate) {
    try {
      candidate.get();
      return true;
    } catch (CoreException rejected) {
      return false;
    }
  }

  private void submit() {
    // Server-side re-check: a disabled button is not a security boundary.
    if (!binder.writeBeanIfValid(draft)) {
      binder.validate();
      return;
    }
    onCreate.accept(new ProjectScaffold(draft.getName(), draft.getDatabase(), draft.getAuthor(), draft.getFormat()));
  }

  /** The files the scaffold will create, under the typed directory name (a placeholder while empty). */
  private void refreshFiles() {
    ChangelogFormat selected = format.getValue() == null ? ChangelogFormat.YAML : format.getValue();
    String directory = name.getValue().isBlank()
        ? getTranslation("firstlaunch.newProject.files.namePlaceholder")
        : name.getValue().trim();
    files.removeAll();
    for (Path file : new ProjectScaffold(OK_NAME, OK_DATABASE, OK_AUTHOR, selected).files()) {
      files.add(new ListItem(directory + "/" + file.toString().replace('\\', '/')));
    }
  }

  /** Mutable form bean behind the {@link Binder}. */
  private static final class Draft {

    private String name = "";
    private String database = DEFAULT_DATABASE;
    private String author;
    private ChangelogFormat format = ChangelogFormat.YAML;

    private Draft(String author) {
      this.author = author;
    }

    private String getName() {
      return name;
    }

    private void setName(String name) {
      this.name = name;
    }

    private String getDatabase() {
      return database;
    }

    private void setDatabase(String database) {
      this.database = database;
    }

    private String getAuthor() {
      return author;
    }

    private void setAuthor(String author) {
      this.author = author;
    }

    private ChangelogFormat getFormat() {
      return format;
    }

    private void setFormat(ChangelogFormat format) {
      this.format = format;
    }
  }
}
