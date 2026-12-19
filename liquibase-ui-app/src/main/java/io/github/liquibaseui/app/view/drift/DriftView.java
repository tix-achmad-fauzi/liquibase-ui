package io.github.liquibaseui.app.view.drift;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasTheme;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.port.DriftDetectionPort.DriftReport;
import io.github.liquibaseui.core.port.DriftDetectionPort.DriftRequest;
import io.github.liquibaseui.core.service.DriftDetectionService;
import io.github.liquibaseui.core.service.EnvironmentService;
import jakarta.annotation.security.PermitAll;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Drift detection (FR-19, AC20): a manual check of whether one environment's schema has drifted
 * from a baseline environment, for the selected logical database, through
 * {@link DriftDetectionService}. Each environment stands for its JDBC connection of that logical
 * database, so credentials come from the vault and are never typed here. The baseline defaults to
 * the environment before the checked one in rank order (its promotion predecessor) and can be
 * changed. The check runs off the request thread only when started: there is no polling (v5
 * guardrail). Both databases are only read, so nothing is audited. Every role may use it
 * (FR-V7-03).
 */
@Route(value = "drift", layout = MainLayout.class)
@PermitAll
public class DriftView extends VerticalLayout implements HasDynamicTitle {

  static final String KIND_COLUMN = "kind";
  static final String TYPE_COLUMN = "type";
  static final String OBJECT_COLUMN = "object";
  static final String DETAIL_COLUMN = "detail";

  /** An environment of the selected logical database and the JDBC connection that stands for it. */
  record Target(Environment environment, DatabaseConnection connection) {

    Target {
      Objects.requireNonNull(environment, "environment is required");
      Objects.requireNonNull(connection, "connection is required");
    }
  }

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final DriftDetectionService driftDetectionService;
  private final EnvironmentService environmentService;
  private final Paragraph emptyState = new Paragraph();
  private final Paragraph intro = new Paragraph();
  private final ComboBox<Target> target = new ComboBox<>();
  private final ComboBox<Target> baseline = new ComboBox<>();
  private final TextField schema = new TextField();
  private final Button run = new Button();
  private final HorizontalLayout inputRow;
  private final Div inputs = new Div();
  private final DriftReportPanel report = new DriftReportPanel();
  private List<Target> targets = List.of();
  private String checkedTargetName;
  private String checkedBaselineName;
  private boolean running;
  private BackgroundTasks.Handle checking = BackgroundTasks.Handle.NONE;

  public DriftView(
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      DriftDetectionService driftDetectionService,
      EnvironmentService environmentService
  ) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.driftDetectionService = driftDetectionService;
    this.environmentService = environmentService;
    setId("screen-drift");
    emptyState.setId("drift-empty");
    emptyState.setVisible(false);
    intro.setId("drift-intro");
    intro.setText(getTranslation("drift.intro"));
    intro.addClassName("lbui-intro--drift");
    environmentField(target, "drift-target", "drift.target");
    environmentField(baseline, "drift-baseline", "drift.baseline");
    target.setWidth("240px");
    baseline.setWidth("260px");
    schema.setWidth("220px");
    for (Component field : List.of(baseline, schema)) {
      ((HasTheme) field).addThemeName("helper-above-field");
    }
    baseline.setHelperText(getTranslation("drift.baseline.helper"));
    target.addValueChangeListener(event -> selectDefaultBaseline(event.getValue()));
    schema.setId("drift-schema");
    schema.setLabel(getTranslation("drift.schema"));
    schema.setHelperText(getTranslation("drift.schema.helper"));
    schema.addValueChangeListener(event -> showReport(null));
    run.setId("drift-run");
    run.setText(getTranslation("drift.run"));
    run.addThemeVariants(ButtonVariant.PRIMARY);
    run.addClickListener(event -> check());
    inputRow = new HorizontalLayout(target, baseline, schema, run);
    inputRow.setAlignItems(FlexComponent.Alignment.END);
    inputRow.setPadding(false);
    inputRow.setWrap(true);
    inputs.addClassName("lbui-drift-inputs");
    inputs.add(intro, inputRow);
    showReport(null);
    refreshRun();
    addClassNames("lbui-page", "lbui-page--narrow");
    setPadding(false);
    setSpacing(false);
    add(emptyState, inputs, report);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("drift").labelKey()));
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    Project project = projectSession.project().orElse(null);
    LogicalDatabase logicalDatabase = projectSession.selectedLogicalDatabase().orElse(null);
    targets = project == null || logicalDatabase == null ? List.of() : targets(project, logicalDatabase);
    long environments = targets.stream().map(value -> value.environment().id()).distinct().count();
    boolean usable = environments >= 2;
    emptyState.setVisible(project != null && !usable);
    if (project != null && !usable) {
      emptyState.setText(getTranslation(logicalDatabase == null ? "drift.noLogicalDatabase" : "drift.noEnvironments"));
    }
    inputs.setVisible(usable);
    target.setItems(targets);
    baseline.setItems(targets);
    showReport(null);
    refreshRun();
  }

  /** The logical database's JDBC connections, by environment rank and then connection name. */
  private List<Target> targets(Project project, LogicalDatabase logicalDatabase) {
    List<Target> result = new ArrayList<>();
    for (Environment environment : environmentService.orderedByRank(project)) {
      project.connections().stream()
          .filter(connection -> connection.environmentId().equals(environment.id()))
          .filter(connection -> connection.logicalDatabaseId().equals(logicalDatabase.id()))
          .filter(connection -> connection.engine().capabilities().supportsJdbc())
          .sorted(Comparator.comparing(DatabaseConnection::name))
          .map(connection -> new Target(environment, connection))
          .forEach(result::add);
    }
    return List.copyOf(result);
  }

  private void environmentField(ComboBox<Target> field, String id, String labelKey) {
    field.setId(id);
    field.setLabel(getTranslation(labelKey));
    field.setItemLabelGenerator(value -> getTranslation("drift.environmentItem",
        value.environment().name(), value.connection().name()));
    field.addValueChangeListener(event -> {
      showReport(null);
      refreshRun();
    });
  }

  /** Baseline = the nearest lower-ranked environment, when the checked environment has one. */
  private void selectDefaultBaseline(Target checked) {
    if (checked == null) {
      return;
    }
    int rank = checked.environment().rank().value();
    targets.stream()
        .filter(value -> value.environment().rank().value() < rank)
        .reduce((first, second) -> second)
        .ifPresentOrElse(baseline::setValue, () -> {
          if (sameEnvironment(baseline.getValue(), checked)) {
            baseline.clear();
          }
        });
  }

  private static boolean sameEnvironment(Target left, Target right) {
    return left != null && right != null && left.environment().id().equals(right.environment().id());
  }

  private void refreshRun() {
    run.setEnabled(!running && target.getValue() != null && baseline.getValue() != null
        && !sameEnvironment(target.getValue(), baseline.getValue()));
  }

  private void check() {
    Target checked = target.getValue();
    Target reference = baseline.getValue();
    DriftRequest request = new DriftRequest(reference.connection().id(), checked.connection().id(),
        schema.getValue().isBlank() ? null : schema.getValue().trim());
    running = true;
    refreshRun();
    showReport(null);
    checking.cancel();
    checking = backgroundTasks.run(this, () -> driftDetectionService.detect(request), result -> {
      running = false;
      checkedTargetName = checked.environment().name();
      checkedBaselineName = reference.environment().name();
      showReport(result);
      refreshRun();
    }, () -> {
      running = false;
      refreshRun();
    });
  }

  private void showReport(DriftReport result) {
    report.show(result, checkedTargetName, checkedBaselineName);
  }
}
