package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.confirmdialog.ConfirmDialogTester;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.notification.Notification;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** AC19: a dirty Git working tree requires confirmation in a dialog before any execute. */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class DirtyTreeConfirmDialogTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-dirty-tree");
  private static final Path ROOT = Path.of("/workspace/orders");

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @Autowired
  private DirtyTreeConfirmationService service;

  private final BackgroundTasks inline = new BackgroundTasks((Executor) Runnable::run);
  private final AtomicBoolean proceeded = new AtomicBoolean();
  private final AtomicBoolean cancelled = new AtomicBoolean();
  private Div owner;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  @BeforeEach
  void attachOwner() {
    owner = new Div();
    UI.getCurrent().add(owner);
  }

  @Test
  void cleanTree_proceedsWithoutDialog() {
    givenStatus(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));

    confirmBeforeExecute();

    assertThat(proceeded).isTrue();
    assertThat($(ConfirmDialog.class).exists()).isFalse();
  }

  @Test
  void dirtyTree_showsCountAndProceedsOnlyOnConfirm() {
    givenStatus(new GitStatusPort.GitStatus(Optional.of("main"), 3, true));

    confirmBeforeExecute();

    assertThat(proceeded).as("waits for the answer").isFalse();
    ConfirmDialogTester dialog = test($(ConfirmDialog.class).id("dirty-tree-dialog"));
    assertThat(dialog.getHeader()).isEqualTo("Uncommitted changes");
    assertThat(dialog.getText()).isEqualTo("The project has 3 uncommitted change(s) in Git. Execute anyway?");

    dialog.confirm();

    assertThat(proceeded).isTrue();
    assertThat(cancelled).isFalse();
  }

  @Test
  void dirtyTree_cancelBlocksExecution() {
    givenStatus(new GitStatusPort.GitStatus(Optional.of("main"), 1, true));

    confirmBeforeExecute();
    test($(ConfirmDialog.class).id("dirty-tree-dialog")).cancel();

    assertThat(proceeded).isFalse();
    assertThat(cancelled).isTrue();
  }

  @Test
  void gitFailure_neverProceeds() {
    when(gitStatusPort.status(any(), any())).thenThrow(new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "jgit"));

    confirmBeforeExecute();

    assertThat(proceeded).isFalse();
    assertThat(cancelled).isTrue();
    assertThat(test($(Notification.class).first()).getText())
        .isEqualTo("Something went wrong. See the server log for details.");
  }

  private void confirmBeforeExecute() {
    DirtyTreeConfirmDialog.confirmBeforeExecute(
        owner, inline, service, ROOT, () -> proceeded.set(true), () -> cancelled.set(true));
    roundTrip();
  }

  private void givenStatus(GitStatusPort.GitStatus status) {
    when(gitStatusPort.status(any(), any())).thenReturn(status);
  }
}
