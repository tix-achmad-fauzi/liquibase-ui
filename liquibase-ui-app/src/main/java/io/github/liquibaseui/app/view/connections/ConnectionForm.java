package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.Pill;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineCapabilities;
import io.github.liquibaseui.core.domain.project.EngineCapabilities.ConnectionStyle;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.port.ConnectionTester.ConnectionTestResult;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * Detail panel of the Connections master-detail (mockup 6): name, engine pill and the Test button in
 * the header, the outcome of the last test as a banner, then the fields. Which fields show depends
 * only on the selected engine's {@link EngineCapabilities}.
 *
 * <p>The password field is never bound or filled from the server (AC7); it shows only what the
 * ADMIN types, and the view clears it after saving. For OPERATORs the form is read-only and has no
 * password field. A failed test shows the translated error code, never the raw driver message.
 */
class ConnectionForm extends Composite<Panel> {

  private final Binder<ConnectionDraft> binder = new Binder<>();
  private final FormBinding form = new FormBinding(binder, this);
  private final Pill engineBadge = new Pill("");
  private final Span title = new Span();
  private final TestOutcome testResult = new TestOutcome();
  private final TextField name = form.textField("name");
  private final ConnectionSelectors selectors = new ConnectionSelectors(this::getTranslation);
  private final ComboBox<EnvironmentId> environment = selectors.environment;
  private final ComboBox<LogicalDatabaseId> logicalDatabase = selectors.logicalDatabase;
  private final ComboBox<EngineType> engineType = selectors.engineType;
  private final TextField host = form.textField("host");
  private final IntegerField port = form.integerField("port");
  private final TextField database = form.textField("database");
  private final TextField urlOverride = form.textField("urlOverride");
  private final TextField connectionString = form.textField("connectionString");
  private final TextField username = form.textField("username");
  private final PasswordField password = new PasswordField();
  private final ArtifactSelectors artifacts = new ArtifactSelectors(form);
  private final TunnelSection tunnel = new TunnelSection(form, () -> supports(EngineCapabilities::supportsSshTunnel), this::applyVariant);
  private final PortDefaults portDefaults = new PortDefaults(port);
  private ConnectionDraft draft;

  ConnectionForm(boolean editable, Runnable onTest, Runnable onSave) {
    Panel panel = getContent();
    panel.setId("connection-form");
    title.setId("connection-form-title");
    title.setText(getTranslation("connections.form.newTitle"));
    Div heading = new Div(title, engineBadge);
    heading.addClassName("lbui-connection-title");
    panel.getContent().setTitle(heading);
    HorizontalLayout actions = selectors.actions(editable, onTest, onSave);
    panel.setActions(actions);

    engineType.addValueChangeListener(event -> {
      portDefaults.applyIfFromClient(event.isFromClient(), event.getValue());
      applyVariant();
    });
    FormLayout fields = new FormLayout(name, environment, logicalDatabase, engineType, host, port, database,
        username, urlOverride, connectionString);
    fields.add(artifacts.components());
    if (editable) {
      fields.add(selectors.configurePassword(password));
    }
    Span note = new Span(getTranslation("connections.form.note"));
    note.addClassName("lbui-text-tertiary");
    Div body = new Div(testResult, fields, tunnel, new Paragraph(note));
    body.addClassName("lbui-form-body");
    panel.add(body);

    bindFields();
    binder.setReadOnly(!editable);
    panel.setVisible(false);
  }

  /** Item sets for the selectors: the project's environments and logical databases, scanned JARs. */
  void setChoices(Project project, List<Environment> environmentsByRank, ArtifactChoices artifactChoices) {
    artifacts.setChoices(artifactChoices);
    selectors.setChoices(project, environmentsByRank);
  }

  /** Shows {@code connectionDraft} (a saved connection or a new one); clears password and test result. */
  void edit(ConnectionDraft connectionDraft) {
    this.draft = Objects.requireNonNull(connectionDraft, "draft is required");
    password.clear();
    testResult.clear();
    binder.readBean(connectionDraft);
    portDefaults.reset(connectionDraft);
    title.setText(connectionDraft.persisted()
        ? connectionDraft.getName()
        : getTranslation("connections.form.newTitle"));
    getContent().setVisible(true);
    applyVariant();
  }

  void hide() {
    draft = null;
    password.clear();
    testResult.clear();
    getContent().setVisible(false);
  }

  Optional<ConnectionDraft> draft() {
    return Optional.ofNullable(draft);
  }

  /** Writes the fields into the draft when they are valid; the connection they describe. */
  Optional<DatabaseConnection> validatedConnection() {
    if (draft == null || !binder.writeBeanIfValid(draft)) {
      return Optional.empty();
    }
    return Optional.of(draft.toConnection());
  }

  /** The typed password (empty if none); the caller wipes the copy. */
  char[] typedPassword() {
    return password.getValue().toCharArray();
  }

  void clearPassword() {
    password.clear();
  }

  /** Capabilities of the selected engine. */
  Optional<EngineCapabilities> capabilities() {
    return Optional.ofNullable(engineType.getValue()).map(EngineType::capabilities);
  }

  /** Shows the outcome of a test as a banner. */
  void showTestResult(ConnectionTestResult result) {
    testResult.show(result);
  }

  private void bindFields() {
    String required = form.required();
    BooleanSupplier always = () -> true;
    BooleanSupplier hostPort = () -> supports(EngineCapabilities::requiresHostAndPort);
    BooleanSupplier connectionStringStyle = () -> !supports(EngineCapabilities::supportsJdbc);
    BooleanSupplier urlOnly = () -> capabilities()
        .map(value -> value.connectionStyle() == ConnectionStyle.JDBC_URL_ONLY).orElse(false);
    form.requiredWhen(name, always, ConnectionDraft::getName, ConnectionDraft::setName);
    binder.forField(environment).asRequired(required)
        .bind(ConnectionDraft::getEnvironmentId, ConnectionDraft::setEnvironmentId);
    binder.forField(logicalDatabase).asRequired(required)
        .bind(ConnectionDraft::getLogicalDatabaseId, ConnectionDraft::setLogicalDatabaseId);
    binder.forField(engineType).asRequired(required)
        .bind(ConnectionDraft::getEngineType, ConnectionDraft::setEngineType);
    artifacts.bind(connectionStringStyle);
    form.requiredWhen(host, hostPort, ConnectionDraft::getHost, ConnectionDraft::setHost);
    form.portWhen(port, hostPort, true, ConnectionDraft::getPort, ConnectionDraft::setPort);
    form.requiredWhen(database, always, ConnectionDraft::getDatabase, ConnectionDraft::setDatabase);
    form.requiredWhen(username, always, ConnectionDraft::getUsername, ConnectionDraft::setUsername);
    form.requiredWhen(urlOverride, urlOnly, ConnectionDraft::getUrlOverride, ConnectionDraft::setUrlOverride);
    form.requiredWhen(connectionString, connectionStringStyle,
        ConnectionDraft::getConnectionString, ConnectionDraft::setConnectionString);
  }

  /** Shows the fields of the selected engine's connection style. */
  private void applyVariant() {
    Optional<EngineCapabilities> selected = capabilities();
    boolean jdbc = supports(EngineCapabilities::supportsJdbc);
    boolean hostPort = supports(EngineCapabilities::requiresHostAndPort);
    host.setVisible(hostPort);
    port.setVisible(hostPort);
    urlOverride.setVisible(selected.isPresent() && jdbc);
    urlOverride.setLabel(getTranslation(hostPort ? "connections.form.urlOverride" : "connections.form.jdbcUrl"));
    connectionString.setVisible(selected.isPresent() && !jdbc);
    artifacts.apply(selected.isPresent(), jdbc);
    tunnel.apply();
    engineBadge.setText(selected.isPresent() ? engineLabel(engineType.getValue()) : "");
    engineBadge.setVisible(selected.isPresent());
  }

  private boolean supports(Function<EngineCapabilities, Boolean> capability) {
    return capabilities().map(capability).orElse(false);
  }

  private String engineLabel(EngineType type) {
    return selectors.engineLabel(type);
  }
}
