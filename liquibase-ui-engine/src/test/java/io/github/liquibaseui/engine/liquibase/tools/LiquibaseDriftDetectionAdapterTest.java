package io.github.liquibaseui.engine.liquibase.tools;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.DriftDetectionPort;
import io.github.liquibaseui.core.port.SchemaToolsPort;
import java.util.List;
import org.junit.jupiter.api.Test;

class LiquibaseDriftDetectionAdapterTest {

  @Test
  void detect_whenDiffReportsMissingObjects_mapsDriftItems() {
    SchemaToolsPort schemaToolsPort = schemaToolsResult(
        new SchemaToolsPort.SchemaDiffResult(
            true,
            "Differences detected",
            List.of("Missing Table(s): orders", "Changed Column(s): public.orders.amount")
        )
    );
    LiquibaseDriftDetectionAdapter adapter = new LiquibaseDriftDetectionAdapter(schemaToolsPort);

    DriftDetectionPort.DriftReport report = adapter.detect(new DriftDetectionPort.DriftRequest(
        ConnectionId.random(),
        ConnectionId.random(),
        null
    ));

    assertThat(report.driftDetected()).isTrue();
    assertThat(report.items()).hasSize(2);
    assertThat(report.summary()).contains("Drift detected");
  }

  @Test
  void detect_whenDiffReportsNoDifferences_returnsEmptyReport() {
    SchemaToolsPort schemaToolsPort = schemaToolsResult(
        new SchemaToolsPort.SchemaDiffResult(
            false,
            "No differences detected",
            List.of("No differences detected")
        )
    );
    LiquibaseDriftDetectionAdapter adapter = new LiquibaseDriftDetectionAdapter(schemaToolsPort);

    DriftDetectionPort.DriftReport report = adapter.detect(new DriftDetectionPort.DriftRequest(
        ConnectionId.random(),
        ConnectionId.random(),
        null
    ));

    assertThat(report.driftDetected()).isFalse();
    assertThat(report.items()).isEmpty();
    assertThat(report.summary()).isEqualTo("No drift detected");
  }

  @Test
  void detect_whenLiquibaseReportsNoneSections_ignoresThem() {
    DriftDetectionPort.DriftReport report = detect(new SchemaToolsPort.SchemaDiffResult(false, "No differences detected", List.of(
        "Reference Database: app @ jdbc:postgresql://staging-db:5432/orders (Default Schema: public)",
        "Comparison Database: app @ jdbc:postgresql://prod-db:5432/orders (Default Schema: public)",
        "Compared Schemas: public",
        "Product Name: EQUAL",
        "Product Version: EQUAL",
        "Missing Column(s): NONE",
        "Unexpected Column(s): NONE",
        "Changed Column(s): NONE",
        "Missing Table(s): NONE",
        "Unexpected Table(s): NONE",
        "Changed Table(s): NONE"
    )));

    assertThat(report.driftDetected()).isFalse();
    assertThat(report.items()).isEmpty();
  }

  @Test
  void detect_whenLiquibaseListsObjectsBelowTheirSection_mapsOneItemPerObject() {
    DriftDetectionPort.DriftReport report = detect(new SchemaToolsPort.SchemaDiffResult(true, "Differences detected", List.of(
        "Reference Database: app @ jdbc:postgresql://staging-db:5432/orders (Default Schema: public)",
        "Product Name: EQUAL",
        "Product Version:",
        "Reference:   '16.4'",
        "Target: '15.8'",
        "Missing Column(s):",
        "public.orders.discount",
        "public.orders.coupon",
        "Unexpected Index(s): NONE",
        "Changed Column(s):",
        "public.orders.amount",
        "type changed from 'numeric(12,2)' to 'numeric(10,2)'",
        "nullable changed from 'false' to 'true'",
        "public.orders.status",
        "defaultValue changed from 'NEW' to 'null'",
        "Missing Primary Key(s): NONE",
        "Unexpected Table(s):",
        "SCHEMA: public",
        "legacy_orders"
    )));

    assertThat(report.driftDetected()).isTrue();
    assertThat(report.items()).containsExactly(
        new DriftDetectionPort.DriftItem("MISSING_COLUMN", "public.orders.discount", "Missing Column: public.orders.discount"),
        new DriftDetectionPort.DriftItem("MISSING_COLUMN", "public.orders.coupon", "Missing Column: public.orders.coupon"),
        new DriftDetectionPort.DriftItem("CHANGED_COLUMN", "public.orders.amount",
            "type changed from 'numeric(12,2)' to 'numeric(10,2)'; nullable changed from 'false' to 'true'"),
        new DriftDetectionPort.DriftItem("CHANGED_COLUMN", "public.orders.status", "defaultValue changed from 'NEW' to 'null'"),
        new DriftDetectionPort.DriftItem("UNEXPECTED_TABLE", "legacy_orders", "Unexpected Table: legacy_orders")
    );
    assertThat(report.summary()).isEqualTo("Drift detected: 5 difference(s)");
  }

  @Test
  void detect_whenDifferencesCannotBeAttributed_reportsOneSchemaItem() {
    DriftDetectionPort.DriftReport report = detect(new SchemaToolsPort.SchemaDiffResult(true, "Differences detected", List.of(
        "Missing Table(s):",
        "Changed View(s): NONE"
    )));

    assertThat(report.items()).containsExactly(new DriftDetectionPort.DriftItem("DRIFT", "schema", "Differences detected"));
  }

  private static DriftDetectionPort.DriftReport detect(SchemaToolsPort.SchemaDiffResult diffResult) {
    return new LiquibaseDriftDetectionAdapter(schemaToolsResult(diffResult))
        .detect(new DriftDetectionPort.DriftRequest(ConnectionId.random(), ConnectionId.random(), null));
  }

  private static SchemaToolsPort schemaToolsResult(SchemaToolsPort.SchemaDiffResult diffResult) {
    return new SchemaToolsPort() {
      @Override
      public SchemaDiffResult diff(SchemaDiffRequest request) {
        return diffResult;
      }

      @Override
      public GenerateChangelogResult generateChangelog(GenerateChangelogRequest request) {
        throw new UnsupportedOperationException();
      }
    };
  }
}
