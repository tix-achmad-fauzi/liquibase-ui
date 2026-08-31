package io.github.liquibaseui.app.service;

import io.github.liquibaseui.app.navigation.NavigationStructure;
import io.github.liquibaseui.app.navigation.NavigationStructure.Destination;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import java.nio.file.Path;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import org.springframework.stereotype.Component;

@Component
public class StartupStateService {

  private final ArtifactRegistry artifactRegistry;
  private final Path appHomeDirectory;
  private final ReadOnlyBooleanWrapper projectOpen = new ReadOnlyBooleanWrapper(false);
  private final ReadOnlyBooleanWrapper driversAvailable = new ReadOnlyBooleanWrapper(false);
  private final ReadOnlyObjectWrapper<Destination> destination = new ReadOnlyObjectWrapper<>(
      NavigationStructure.defaultWhenProjectClosed()
  );

  public StartupStateService(ArtifactRegistry artifactRegistry, Path appHomeDirectory) {
    this.artifactRegistry = artifactRegistry;
    this.appHomeDirectory = appHomeDirectory;
    refreshDestination();
  }

  public void markProjectOpened() {
    projectOpen.set(true);
    refreshDestination();
  }

  public void markProjectClosed() {
    projectOpen.set(false);
    refreshDestination();
  }

  public boolean scanDrivers() {
    ArtifactRegistry.RegistrySnapshot snapshot = artifactRegistry.scan(
        appHomeDirectory.resolve("drivers"),
        appHomeDirectory.resolve("extensions")
    );
    return !snapshot.drivers().isEmpty();
  }

  public void setDriversAvailable(boolean available) {
    driversAvailable.set(available);
    refreshDestination();
  }

  public void refreshDrivers() {
    setDriversAvailable(scanDrivers());
  }

  public boolean hasDriversAvailable() {
    return driversAvailable.get();
  }

  public Destination currentDestination() {
    return destination.get();
  }

  public ReadOnlyObjectProperty<Destination> destinationProperty() {
    return destination.getReadOnlyProperty();
  }

  public ReadOnlyBooleanProperty projectOpenProperty() {
    return projectOpen.getReadOnlyProperty();
  }

  public ReadOnlyBooleanProperty driversAvailableProperty() {
    return driversAvailable.getReadOnlyProperty();
  }

  private void refreshDestination() {
    if (!projectOpen.get()) {
      destination.set(NavigationStructure.defaultWhenProjectClosed());
      return;
    }
    destination.set(NavigationStructure.defaultWhenProjectOpened());
  }
}
