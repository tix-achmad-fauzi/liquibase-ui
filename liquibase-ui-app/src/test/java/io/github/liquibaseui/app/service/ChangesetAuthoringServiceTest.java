package io.github.liquibaseui.app.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.app.service.ChangesetAuthoringService.AuthoringFormat;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.AuthoringRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChangesetAuthoringServiceTest {

  @TempDir
  Path tempDir;

  private final ChangesetAuthoringService service = new ChangesetAuthoringService();

  @Test
  void generateAndValidate_whenXmlRequested_writesValidChangelog() throws Exception {
    Path file = service.generateAndValidate(new AuthoringRequest(
        tempDir,
        Path.of("db/generated/authoring.xml"),
        AuthoringFormat.XML,
        "v5-xml-1",
        "tester",
        "add region column",
        "ALTER TABLE demo ADD COLUMN region VARCHAR(64);"
    ));

    assertTrue(Files.exists(file));
    assertTrue(Files.readString(file).contains("<databaseChangeLog"));
  }

  @Test
  void generateAndValidate_whenYamlRequested_writesValidChangelog() throws Exception {
    Path file = service.generateAndValidate(new AuthoringRequest(
        tempDir,
        Path.of("db/generated/authoring.yaml"),
        AuthoringFormat.YAML,
        "v5-yaml-1",
        "tester",
        "seed data patch",
        "UPDATE demo SET region = 'APAC';"
    ));

    assertTrue(Files.exists(file));
    assertTrue(Files.readString(file).contains("databaseChangeLog:"));
  }
}
