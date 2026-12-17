package io.github.liquibaseui.app.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.core.port.GitStatusPort;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PresentationViewsTest {

  @Test
  void gateSummary_whenRowsGiven_countsPassAndBlocked() {
    GateSummary summary = GateSummary.of(List.of(
        new GateRowView(1, "Continuity", "PASS", "OK"),
        new GateRowView(2, "Target drift", "BLOCKED", "Checksum mismatch")
    ));

    assertEquals(new GateSummary(2, 1, 1), summary);
  }

  @Test
  void gitBadge_whenBranchAndUncommittedChangesPresent_exposesVisibleBadges() {
    GitBadgeView badge = GitBadgeView.of(new GitStatusPort.GitStatus(Optional.of(" main "), 2, true));

    assertEquals("main", badge.branch());
    assertTrue(badge.branchVisible());
    assertEquals(2, badge.uncommittedCount());
    assertTrue(badge.uncommittedVisible());
  }

  @Test
  void gitBadge_whenRepositoryUnavailable_hidesBothBadges() {
    GitBadgeView badge = GitBadgeView.of(new GitStatusPort.GitStatus(Optional.empty(), 0, false));

    assertEquals(GitBadgeView.none(), badge);
    assertFalse(badge.branchVisible());
    assertFalse(badge.uncommittedVisible());
  }

  @Test
  void records_whenInvalid_rejectInput() {
    assertThrows(IllegalArgumentException.class, () -> new GateRowView(0, "g", "PASS", ""));
    assertThrows(IllegalArgumentException.class, () -> new RollbackRowView(0, "c", "", true, true, ""));
    assertThrows(IllegalArgumentException.class, () -> new ChangelogEntryView(0, "p", "a", "i", "", "", "defined", "sql", false));
    assertThrows(IllegalArgumentException.class, () -> new EnvironmentCardView("dev", 0, 0, 0));
    assertThrows(IllegalArgumentException.class, () -> new EnvironmentCardView("dev", 1, 3, 2));
    assertThrows(IllegalArgumentException.class, () -> new MatrixRowView(-1, "k", Map.of()));
    assertThrows(IllegalArgumentException.class, () -> new MatrixCellView(" ", "d", "h"));
    assertThrows(NullPointerException.class, () -> new AuditRowView(null, "", "", "", "", "", "", "", "", "", ""));
    assertThrows(IllegalArgumentException.class, () -> new GitBadgeView("main", -1));
  }
}
