package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ExecutionDirtyTreeGuardControllerTest {

  @Test
  void promoteDdlExecute_whenUserCancelsDirtyWarning_doesNotProceed() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    PromoteDdlController controller = new PromoteDdlController(viewModel, confirmationService(false));

    controller.executePromoteAction();

    assertEquals("Idle", viewModel.statusProperty().get());
  }

  @Test
  void promoteDdlExecute_whenUserConfirmsDirtyWarning_proceeds() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    PromoteDdlController controller = new PromoteDdlController(viewModel, confirmationService(true));

    controller.executePromoteAction();

    assertEquals("Executing promote DDL", viewModel.statusProperty().get());
  }

  @Test
  void dataFixesRun_whenUserCancelsDirtyWarning_doesNotProceed() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    DataFixesController controller = new DataFixesController(viewModel, confirmationService(false));

    controller.runAction();

    assertEquals("Idle", viewModel.statusProperty().get());
  }

  @Test
  void dataFixesRun_whenUserConfirmsDirtyWarning_proceeds() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    DataFixesController controller = new DataFixesController(viewModel, confirmationService(true));

    controller.runAction();

    assertEquals("Executing data fixes", viewModel.statusProperty().get());
  }

  @Test
  void rollbackExecute_whenUserCancelsDirtyWarning_doesNotProceed() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    RollbackController controller = new RollbackController(viewModel, confirmationService(false));

    controller.executeRollbackAction();

    assertEquals("Idle", viewModel.statusProperty().get());
  }

  @Test
  void rollbackExecute_whenUserConfirmsDirtyWarning_proceeds() {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    RollbackController controller = new RollbackController(viewModel, confirmationService(true));

    controller.executeRollbackAction();

    assertEquals("Executing rollback", viewModel.statusProperty().get());
  }

  private static DirtyTreeConfirmationService confirmationService(boolean confirmed) {
    return new DirtyTreeConfirmationService(alwaysDirtyStatus(), ignoredCount -> confirmed);
  }

  private static GitStatusPort alwaysDirtyStatus() {
    return new GitStatusPort() {
      @Override
      public Optional<String> currentBranch(Path projectRoot) {
        return Optional.of("main");
      }

      @Override
      public int uncommittedCount(Path projectRoot, List<Path> scopedPaths) {
        return 2;
      }

      @Override
      public boolean isDirty(Path projectRoot, List<Path> scopedPaths) {
        return true;
      }

      @Override
      public GitStatus status(Path projectRoot, List<Path> scopedPaths) {
        return new GitStatus(Optional.of("main"), 2, true);
      }
    };
  }
}
