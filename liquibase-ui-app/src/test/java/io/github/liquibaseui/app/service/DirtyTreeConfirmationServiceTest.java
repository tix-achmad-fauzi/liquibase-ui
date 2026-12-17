package io.github.liquibaseui.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.GitStatusPort.GitStatus;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** AC19: a dirty working tree asks before execute; the project root comes from the caller. */
class DirtyTreeConfirmationServiceTest {

  private static final Path PROJECT_ROOT = Path.of("/workspace/orders");

  private final GitStatusPort gitStatusPort = mock(GitStatusPort.class);
  private final DirtyTreeConfirmationService service = new DirtyTreeConfirmationService(gitStatusPort);
  private final AtomicInteger promptCalls = new AtomicInteger();
  private final AtomicBoolean proceeded = new AtomicBoolean();
  private final AtomicBoolean cancelled = new AtomicBoolean();

  @Test
  void inspect_readsTheGivenProjectRootNotTheWorkingDirectory() {
    GitStatus status = new GitStatus(Optional.of("main"), 3, true);
    when(gitStatusPort.status(PROJECT_ROOT, List.of(PROJECT_ROOT))).thenReturn(status);

    assertThat(service.inspect(PROJECT_ROOT)).isEqualTo(status);
    verify(gitStatusPort).status(PROJECT_ROOT, List.of(PROJECT_ROOT));
  }

  @Test
  void confirmBeforeExecute_whenWorkingTreeClean_proceedsWithoutPrompt() {
    service.confirmBeforeExecute(clean(), answering(false), () -> proceeded.set(true), () -> cancelled.set(true));

    assertThat(promptCalls).hasValue(0);
    assertThat(proceeded).isTrue();
    assertThat(cancelled).isFalse();
  }

  @Test
  void confirmBeforeExecute_whenWorkingTreeDirtyAndUserCancels_blocksExecution() {
    service.confirmBeforeExecute(dirty(3), answering(false), () -> proceeded.set(true), () -> cancelled.set(true));

    assertThat(promptCalls).hasValue(1);
    assertThat(proceeded).isFalse();
    assertThat(cancelled).isTrue();
  }

  @Test
  void confirmBeforeExecute_whenWorkingTreeDirtyAndUserConfirms_allowsExecution() {
    AtomicInteger askedCount = new AtomicInteger();
    service.confirmBeforeExecute(dirty(2), (count, onConfirm, onCancel) -> {
      askedCount.set(count);
      onConfirm.run();
    }, () -> proceeded.set(true), () -> cancelled.set(true));

    assertThat(askedCount).hasValue(2);
    assertThat(proceeded).isTrue();
    assertThat(cancelled).isFalse();
  }

  @Test
  void confirmBeforeExecute_whileDialogOpen_doesNotProceed() {
    service.confirmBeforeExecute(dirty(1), (count, onConfirm, onCancel) -> promptCalls.incrementAndGet(),
        () -> proceeded.set(true), () -> cancelled.set(true));

    assertThat(promptCalls).hasValue(1);
    assertThat(proceeded).as("only the user's answer proceeds").isFalse();
  }

  private DirtyTreeConfirmationService.ConfirmationPrompt answering(boolean confirm) {
    return (count, onConfirm, onCancel) -> {
      promptCalls.incrementAndGet();
      (confirm ? onConfirm : onCancel).run();
    };
  }

  private static GitStatus clean() {
    return new GitStatus(Optional.of("main"), 0, false);
  }

  private static GitStatus dirty(int count) {
    return new GitStatus(Optional.of("main"), count, true);
  }
}
