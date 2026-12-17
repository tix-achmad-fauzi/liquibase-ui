package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.Pill;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Environments of the open project, ordered by rank (the order "promote" follows), with the
 * protected flag. ADMINs add or edit one in a dialog; the panel hands the proposed list to the view,
 * which warns about a changed promotion order (via {@code EnvironmentService}) and saves it.
 */
class EnvironmentsPanel extends Composite<Panel> {

  private final boolean editable;
  private final Consumer<List<Environment>> onChange;
  private final Grid<Environment> grid = new Grid<>();
  private List<Environment> environments = List.of();

  EnvironmentsPanel(boolean editable, Consumer<List<Environment>> onChange) {
    this.editable = editable;
    this.onChange = onChange;
    Panel card = getContent();
    card.setId("environments-panel");
    card.setTitle(getTranslation("connections.environments.title"));
    grid.setId("environment-grid");
    grid.setAllRowsVisible(true);
    grid.addColumn(Environment::name).setKey("name").setHeader(getTranslation("connections.environments.name"));
    grid.addColumn(environment -> environment.rank().value()).setKey("rank")
        .setHeader(getTranslation("connections.environments.rank")).setAutoWidth(true).setFlexGrow(0);
    grid.addComponentColumn(environment -> environment.protectedEnvironment()
            ? new Pill(getTranslation("connections.environments.protected.yes"), Pill.Kind.ERROR)
            : new Span(getTranslation("connections.environments.protected.no")))
        .setKey("protected").setHeader(getTranslation("connections.environments.protected"));
    if (editable) {
      grid.addComponentColumn(environment -> {
        Button edit = new Button(getTranslation("connections.edit"), event -> openDialog(environment));
        edit.setId("environment-edit-" + environment.name());
        edit.addThemeVariants(ButtonVariant.AURA_TERTIARY);
        return edit;
      }).setKey("actions").setAutoWidth(true).setFlexGrow(0);
      Button add = new Button(getTranslation("connections.environments.add"), event -> openDialog(null));
      add.setId("environment-add");
      card.setActions(add);
    }
    grid.addClassName("lbui-table");
    card.add(grid);
  }

  /** Shows the environments, already ordered by rank. */
  void show(List<Environment> orderedByRank) {
    environments = List.copyOf(orderedByRank);
    grid.setItems(environments);
  }

  /** Opens the add ({@code existing == null}) or edit dialog. */
  void openDialog(Environment existing) {
    if (!editable) {
      return;
    }
    Dialog dialog = new Dialog();
    dialog.setId("environment-dialog");
    dialog.setHeaderTitle(getTranslation(existing == null
        ? "connections.environments.addTitle"
        : "connections.environments.editTitle"));
    TextField name = new TextField(getTranslation("connections.environments.name"));
    name.setId("environment-name");
    IntegerField rank = new IntegerField(getTranslation("connections.environments.rank"));
    rank.setId("environment-rank");
    rank.setMin(1);
    rank.setHelperText(getTranslation("connections.environments.rank.helper"));
    Checkbox protectedFlag = new Checkbox(getTranslation("connections.environments.protected"));
    protectedFlag.setId("environment-protected");
    if (existing != null) {
      name.setValue(existing.name());
      rank.setValue(existing.rank().value());
      protectedFlag.setValue(existing.protectedEnvironment());
    } else {
      rank.setValue(environments.stream().mapToInt(value -> value.rank().value()).max().orElse(0) + 1);
    }
    Button save = new Button(getTranslation("connections.form.save"), event -> {
      List<Environment> proposed = proposed(existing, name, rank, protectedFlag);
      if (!proposed.isEmpty()) {
        dialog.close();
        onChange.accept(proposed);
      }
    });
    save.setId("environment-save");
    save.addThemeVariants(ButtonVariant.AURA_PRIMARY);
    Button cancel = new Button(getTranslation("connections.cancel"), event -> dialog.close());
    dialog.add(name, rank, protectedFlag);
    dialog.getFooter().add(cancel, save);
    dialog.open();
  }

  /** The full proposed list, or empty when the dialog input is invalid (errors shown on fields). */
  private List<Environment> proposed(Environment existing, TextField name, IntegerField rank, Checkbox protectedFlag) {
    String trimmed = name.getValue().trim();
    name.setInvalid(trimmed.isEmpty());
    name.setErrorMessage(getTranslation("connections.form.required"));
    Integer rankValue = rank.getValue();
    boolean rankTaken = rankValue != null && environments.stream()
        .anyMatch(other -> other.rank().value() == rankValue && (existing == null || !other.id().equals(existing.id())));
    boolean rankInvalid = rankValue == null || rankValue < 1 || rankTaken;
    rank.setInvalid(rankInvalid);
    rank.setErrorMessage(getTranslation(rankTaken
        ? "connections.environments.rank.taken"
        : "connections.environments.rank.invalid"));
    if (trimmed.isEmpty() || rankInvalid) {
      return List.of();
    }
    Environment edited = new Environment(
        existing == null ? EnvironmentId.random() : existing.id(),
        trimmed,
        new EnvironmentRank(rankValue),
        protectedFlag.getValue());
    List<Environment> result = new ArrayList<>(environments);
    result.removeIf(environment -> environment.id().equals(edited.id()));
    result.add(edited);
    return result;
  }
}
