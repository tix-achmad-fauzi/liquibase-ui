package io.github.liquibaseui.engine.liquibase.tools;

import static org.assertj.core.api.Assertions.assertThat;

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
        new SchemaToolsPort.JdbcConnection("jdbc:postgresql://localhost:5432/ref", "postgres", ""),
        new SchemaToolsPort.JdbcConnection("jdbc:postgresql://localhost:5432/target", "postgres", ""),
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
        new SchemaToolsPort.JdbcConnection("jdbc:postgresql://localhost:5432/ref", "postgres", ""),
        new SchemaToolsPort.JdbcConnection("jdbc:postgresql://localhost:5432/target", "postgres", ""),
        null
    ));

    assertThat(report.driftDetected()).isFalse();
    assertThat(report.items()).isEmpty();
    assertThat(report.summary()).isEqualTo("No drift detected");
  }

  private static SchemaToolsPort schemaToolsResult(SchemaToolsPort.SchemaDiffResult diffResult) {
    return new SchemaToolsPort() {
      @Override
      public SchemaDiffResult diff(SchemaDiffRequest request) {
        return diffResult;
      }

      @Override
      public GenerateChangelogPlan planGenerateChangelog(GenerateChangelogRequest request) {
        throw new UnsupportedOperationException();
      }

      @Override
      public GenerateChangelogResult generateChangelog(GenerateChangelogRequest request) {
        throw new UnsupportedOperationException();
      }
    };
  }
}
