package io.github.liquibaseui.store.project;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LiquibasePropertiesImporterTest {

  @TempDir
  Path tempDir;

  private final LiquibasePropertiesImporter importer = new LiquibasePropertiesImporter();

  @Test
  void parse_whenValidPropertiesPresent_mapsSupportedFields() throws Exception {
    Path properties = tempDir.resolve("liquibase.properties");
    Files.writeString(
        properties,
        """
        url=jdbc:postgresql://localhost:5432/orders
        username=orders_app
        changeLogFile=db/orders/ddl/changelog.yaml
        driver=org.postgresql.Driver
        """
    );

    LiquibasePropertiesImporter.ImportData imported = importer.parse(properties);

    assertThat(imported.url()).contains("jdbc:postgresql://localhost:5432/orders");
    assertThat(imported.username()).contains("orders_app");
    assertThat(imported.changelogFile()).contains("db/orders/ddl/changelog.yaml");
    assertThat(imported.driver()).contains("org.postgresql.Driver");
    assertThat(imported.unsupportedKeys()).isEmpty();
    assertThat(imported.skippedSecretKeys()).isEmpty();
  }

  @Test
  void parse_whenPropertiesArePartial_preservesOnlyAvailableValues() throws Exception {
    Path properties = tempDir.resolve("liquibase.properties");
    Files.writeString(
        properties,
        """
        liquibase.command.url=jdbc:mysql://localhost:3306/orders
        """
    );

    LiquibasePropertiesImporter.ImportData imported = importer.parse(properties);

    assertThat(imported.url()).contains("jdbc:mysql://localhost:3306/orders");
    assertThat(imported.username()).isEmpty();
    assertThat(imported.changelogFile()).isEmpty();
  }

  @Test
  void parse_whenUnsupportedAndSecretKeysPresent_tracksBothSets() throws Exception {
    Path properties = tempDir.resolve("liquibase.properties");
    Files.writeString(
        properties,
        """
        liquibase.command.url=jdbc:postgresql://localhost:5432/orders
        password=plain-text
        logLevel=debug
        """
    );

    LiquibasePropertiesImporter.ImportData imported = importer.parse(properties);

    assertThat(imported.url()).contains("jdbc:postgresql://localhost:5432/orders");
    assertThat(imported.unsupportedKeys()).contains("logLevel");
    assertThat(imported.skippedSecretKeys()).contains("password");
  }
}
