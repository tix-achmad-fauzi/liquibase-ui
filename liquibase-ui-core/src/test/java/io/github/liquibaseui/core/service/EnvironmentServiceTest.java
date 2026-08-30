package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class EnvironmentServiceTest {

  private final EnvironmentService environmentService = new EnvironmentService();

  @Test
  void predecessor_whenRankIsNonConsecutive_returnsNearestLowerEnvironment() {
    Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    Environment stage = new Environment(EnvironmentId.random(), "stage", new EnvironmentRank(5), false);
    Environment prod = new Environment(EnvironmentId.random(), "prod", new EnvironmentRank(9), true);
    Project project = project(List.of(prod, dev, stage));

    var predecessor = environmentService.predecessor(project, prod.id());

    assertThat(predecessor).contains(stage);
  }

  @Test
  void reorderAffectsPromotionHistory_whenRankOrderChanges_returnsTrue() {
    Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    Environment stage = new Environment(EnvironmentId.random(), "stage", new EnvironmentRank(2), false);
    Environment prod = new Environment(EnvironmentId.random(), "prod", new EnvironmentRank(3), true);

    Environment stageMoved = new Environment(stage.id(), "stage", new EnvironmentRank(3), false);
    Environment prodMoved = new Environment(prod.id(), "prod", new EnvironmentRank(2), true);

    boolean affects = environmentService.reorderAffectsPromotionHistory(
        List.of(dev, stage, prod),
        List.of(dev, prodMoved, stageMoved)
    );

    assertThat(affects).isTrue();
  }

  @Test
  void reorderAffectsPromotionHistory_whenOnlyNamesChange_returnsFalse() {
    Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    Environment stage = new Environment(EnvironmentId.random(), "stage", new EnvironmentRank(2), false);

    Environment renamedDev = new Environment(dev.id(), "dev-renamed", new EnvironmentRank(1), false);
    Environment renamedStage = new Environment(stage.id(), "stage-renamed", new EnvironmentRank(2), false);

    boolean affects = environmentService.reorderAffectsPromotionHistory(
        List.of(dev, stage),
        List.of(renamedDev, renamedStage)
    );

    assertThat(affects).isFalse();
  }

  private static Project project(List<Environment> environments) {
    return new Project(
        ProjectId.random(),
        "demo",
        1,
        Path.of("."),
        environments,
        List.of(),
        List.of()
    );
  }
}
