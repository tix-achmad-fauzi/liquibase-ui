package io.github.liquibaseui.app.view.drivers;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import io.github.liquibaseui.app.config.LiquibaseUiProperties;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.security.SecurityRoles;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.CodeBlock;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import jakarta.annotation.security.RolesAllowed;
import java.util.List;

/**
 * Drivers (mockup 8, FR-V7-08, ADMIN only): the JARs the server operator placed in
 * {@code <data-dir>/drivers} and {@code <data-dir>/extensions}, an asynchronous rescan, and the
 * "class loader isolation is not a sandbox" warning (AGENTS.md safety rule 9). There is no upload:
 * JARs are operator-managed (NG-V7c).
 *
 * <p>Scanning hashes every JAR, so it runs through {@link BackgroundTasks}, on each visit and on
 * Rescan. Rescan re-checks the ADMIN role server-side.
 */
@Route(value = "drivers", layout = MainLayout.class)
@RolesAllowed(SecurityRoles.ADMIN)
public class DriversView extends VerticalLayout implements HasDynamicTitle {

  static final int NOTIFICATION_DURATION_MS = 3000;

  private final BackgroundTasks backgroundTasks;
  private final AuthenticationContext authenticationContext;
  private final DriverInventory inventory;
  private final DriverInventoryGrid grid = new DriverInventoryGrid();
  private final Button rescan = new Button();
  private final ProjectSession projectSession;
  private final Banner noDriversNotice;
  private final Div missingDrivers = new Div();

  public DriversView(
      ArtifactRegistry artifactRegistry,
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      AuthenticationContext authenticationContext,
      LiquibaseUiProperties properties
  ) {
    this.backgroundTasks = backgroundTasks;
    this.authenticationContext = authenticationContext;
    this.projectSession = projectSession;
    this.inventory = new DriverInventory(artifactRegistry, properties.dataDir());
    setId("screen-drivers");
    addClassName("lbui-page");
    setPadding(false);

    rescan.setText(getTranslation("drivers.rescan"));
    rescan.setId("rescan-directories");
    rescan.addClickListener(event -> rescan());

    noDriversNotice = new Banner(Banner.Kind.INFO, getTranslation("drivers.noDrivers.title"));
    noDriversNotice.add(new Span(getTranslation("drivers.noDrivers.text")));
    noDriversNotice.getElement().setAttribute("id", "no-drivers-notice");
    noDriversNotice.setVisible(false);
    missingDrivers.setId("missing-drivers");
    missingDrivers.setWidthFull();

    add(directories(), sandboxWarning(), noDriversNotice, missingDrivers, grid);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("drivers").labelKey()));
  }

  /** Scans on every visit: the operator may have changed the folders since the last one. */
  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    scan();
  }

  void rescan() {
    if (!authenticationContext.hasRole(Role.ADMIN.name())) {
      notify("error." + ErrorCode.ACCESS_DENIED.name(), NotificationVariant.ERROR);
      return;
    }
    scan();
  }

  private void scan() {
    rescan.setEnabled(false);
    backgroundTasks.run(this, inventory::scan, this::show, () -> rescan.setEnabled(true));
  }

  private void show(List<DriverRow> rows) {
    grid.show(rows);
    boolean anyUsableDriver = rows.stream()
        .anyMatch(row -> row.kind() == DriverRow.Kind.DRIVER && row.status() != DriverRow.Status.INVALID);
    noDriversNotice.setVisible(!anyUsableDriver);
    showMissingDrivers(MissingDrivers.coordinates(projectSession.project().orElse(null), rows));
    rescan.setEnabled(true);
  }

  /** DRIVER_MISSING banner: one mono block with a copy button per coordinate the project needs. */
  private void showMissingDrivers(List<String> coordinates) {
    missingDrivers.removeAll();
    if (coordinates.isEmpty()) {
      return;
    }
    Banner banner = new Banner(Banner.Kind.WARNING, getTranslation("error." + ErrorCode.DRIVER_MISSING.name()));
    banner.getElement().setAttribute("id", "driver-missing-banner");
    coordinates.forEach(coordinate -> banner.add(
        new CodeBlock(coordinate).withCopyButton(getTranslation("drivers.missing.copy"))));
    missingDrivers.add(banner);
  }

  private Component directories() {
    Span paths = new Span(getTranslation("drivers.directories",
        inventory.driversDirectory().toString(), inventory.extensionsDirectory().toString()));
    paths.setId("driver-directories");
    paths.addClassName("lbui-mono");
    Span description = new Span(getTranslation("drivers.description"));
    description.addClassName("lbui-text-secondary");
    Div text = new Div(paths, new Div(description));
    HorizontalLayout header = new HorizontalLayout(text, rescan);
    header.setWidthFull();
    header.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
    header.setAlignItems(FlexComponent.Alignment.START);
    return header;
  }

  private Component sandboxWarning() {
    Banner warning = new Banner(Banner.Kind.WARNING, getTranslation("drivers.sandbox.title"));
    warning.getElement().setAttribute("id", "sandbox-warning");
    warning.add(new Span(getTranslation("drivers.sandbox.text")));
    return warning;
  }

  private void notify(String key, NotificationVariant variant) {
    Notification notification = new Notification(getTranslation(key), NOTIFICATION_DURATION_MS);
    notification.addThemeVariants(variant);
    notification.open();
  }
}
