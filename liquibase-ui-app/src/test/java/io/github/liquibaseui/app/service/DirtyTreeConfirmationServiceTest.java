package io.github.liquibaseui.app.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.core.port.GitStatusPort;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class DirtyTreeConfirmationServiceTest {

  @Test
  void confirmBeforeExecute_whenWorkingTreeClean_doesNotShowDialog() {
    AtomicInteger promptCalls = new AtomicInteger(0);
    DirtyTreeConfirmationService service = new DirtyTreeConfirmationService(
        constantStatus(new GitStatusPort.GitStatus(Optional.of("main"), 0, false)),
        ignoredCount -> {
          promptCalls.incrementAndGet();
          return false;
        }
    );

    assertTrue(service.confirmBeforeExecute());
    assertEquals(0, promptCalls.get());
  }

  @Test
  void confirmBeforeExecute_whenWorkingTreeDirtyAndUserCancels_blocksExecution() {
    AtomicInteger promptCalls = new AtomicInteger(0);
    DirtyTreeConfirmationService service = new DirtyTreeConfirmationService(
        constantStatus(new GitStatusPort.GitStatus(Optional.of("main"), 3, true)),
        ignoredCount -> {
          promptCalls.incrementAndGet();
          return false;
        }
    );

    assertFalse(service.confirmBeforeExecute());
    assertEquals(1, promptCalls.get());
  }

  @Test
  void confirmBeforeExecute_whenWorkingTreeDirtyAndUserConfirms_allowsExecution() {
    AtomicInteger promptCalls = new AtomicInteger(0);
    DirtyTreeConfirmationService service = new DirtyTreeConfirmationService(
        constantStatus(new GitStatusPort.GitStatus(Optional.of("main"), 2, true)),
        ignoredCount -> {
          promptCalls.incrementAndGet();
          return true;
        }
    );

    assertTrue(service.confirmBeforeExecute());
    assertEquals(1, promptCalls.get());
  }

  private static GitStatusPort constantStatus(GitStatusPort.GitStatus status) {
    return new GitStatusPort() {
      @Override
      public Optional<String> currentBranch(Path projectRoot) {
        return status.branch();
      }

      @Override
      public int uncommittedCount(Path projectRoot, List<Path> scopedPaths) {
        return status.uncommittedCount();
      }

      @Override
      public boolean isDirty(Path projectRoot, List<Path> scopedPaths) {
        return status.dirty();
      }

      @Override
      public GitStatus status(Path projectRoot, List<Path> scopedPaths) {
        return status;
      }
    };
  }
}
