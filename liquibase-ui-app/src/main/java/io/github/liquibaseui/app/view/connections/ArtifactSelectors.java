package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * The driver JAR, Liquibase extension JAR and additional JARs selectors. Items come from the scanned
 * driver folders; a saved reference whose file vanished stays selectable and is labelled "(missing)".
 */
class ArtifactSelectors {

  private final ComboBox<ArtifactId> driver = new ComboBox<>();
  private final ComboBox<String> extension = new ComboBox<>();
  private final MultiSelectComboBox<String> dependencies = new MultiSelectComboBox<>();
  private final FormBinding form;
  private ArtifactChoices choices = ArtifactChoices.NONE;

  ArtifactSelectors(FormBinding form) {
    this.form = form;
    driver.setId("connection-driver");
    driver.setItemLabelGenerator(id -> choices.fileName(id)
        .orElseGet(() -> form.translate("connections.form.missingArtifact", id.mavenCoordinates())));
    extension.setId("connection-extension");
    extension.setLabel(form.translate("connections.form.extension"));
    extension.setItemLabelGenerator(sha -> shaLabel(sha));
    dependencies.setId("connection-dependencies");
    dependencies.setLabel(form.translate("connections.form.dependencies"));
    dependencies.setItemLabelGenerator(sha -> shaLabel(sha));
  }

  /**
   * Binds the selectors. Call after the engine selector is bound: reading a draft sets the engine
   * first, whose listener fills the driver items before the driver value is set.
   */
  void bind(BooleanSupplier connectionStringStyle) {
    form.binder().forField(driver).asRequired(form.required())
        .bind(ConnectionDraft::getDriver, ConnectionDraft::setDriver);
    form.binder().forField(extension)
        .withValidator(value -> !connectionStringStyle.getAsBoolean() || value != null, form.required())
        .bind(ConnectionDraft::getExtensionSha, ConnectionDraft::setExtensionSha);
    form.binder().forField(dependencies)
        .bind(ConnectionDraft::getDependencyShas, ConnectionDraft::setDependencyShas);
  }

  Component[] components() {
    return new Component[] {driver, extension, dependencies};
  }

  void setChoices(ArtifactChoices artifactChoices) {
    this.choices = artifactChoices;
  }

  /** Refreshes items and visibility for the selected engine ({@code hasEngine}, {@code jdbc}). */
  void apply(boolean hasEngine, boolean jdbc) {
    extension.setVisible(hasEngine && !jdbc);
    dependencies.setVisible(hasEngine && !jdbc);
    driver.setLabel(form.translate(jdbc ? "connections.form.driver" : "connections.form.driverJar"));
    ArtifactId currentDriver = driver.getValue();
    driver.setItems(ArtifactChoices.including(jdbc ? choices.jdbcDrivers() : choices.anyJar(), currentDriver));
    driver.setValue(currentDriver);
    String currentExtension = extension.getValue();
    extension.setItems(ArtifactChoices.including(choices.extensionShas(), currentExtension));
    extension.setValue(currentExtension);
    Set<String> currentDependencies = dependencies.getValue();
    List<String> dependencyItems = new ArrayList<>(choices.anyJarShas());
    currentDependencies.stream().filter(sha -> !dependencyItems.contains(sha)).forEach(dependencyItems::add);
    dependencies.setItems(dependencyItems);
    dependencies.setValue(currentDependencies);
  }

  private String shaLabel(String sha256) {
    return choices.fileNameBySha(sha256)
        .orElseGet(() -> form.translate("connections.form.missingArtifact", sha256));
  }
}
