package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** AC9 / TECH §10: the server-side containment check behind every UI-supplied path. */
class WorkspaceFolderPickerContainmentTest {

  @TempDir
  Path temp;

  private Path workspace;
  private Path outside;

  @BeforeEach
  void layout() throws IOException {
    workspace = Files.createDirectories(temp.resolve("workspace")).toRealPath();
    outside = Files.createDirectories(temp.resolve("outside")).toRealPath();
    Files.createDirectories(workspace.resolve("orders-service/db"));
  }

  @Test
  void folderInsideRoot_returnsItsRealPath() {
    assertThat(WorkspaceFolderPicker.requireInside(workspace, workspace.resolve("orders-service")))
        .isEqualTo(workspace.resolve("orders-service"));
    assertThat(WorkspaceFolderPicker.requireInside(workspace, Path.of("orders-service/db")))
        .as("relative to the root").isEqualTo(workspace.resolve("orders-service/db"));
    assertThat(WorkspaceFolderPicker.requireInside(workspace, workspace)).isEqualTo(workspace);
  }

  @Test
  void dotDotEscape_isRejected() {
    assertOutside(workspace.resolve("orders-service/../../outside"));
    assertOutside(Path.of("../outside"));
    assertOutside(outside);
  }

  @Test
  void symlinkEscape_isRejectedButSymlinkInsideIsAllowed() throws IOException {
    Path escape = Files.createSymbolicLink(workspace.resolve("escape"), outside);
    Path inner = Files.createSymbolicLink(workspace.resolve("alias"), workspace.resolve("orders-service"));

    assertOutside(escape);
    assertOutside(escape.resolve("not-yet-created"));
    assertThat(WorkspaceFolderPicker.requireInside(workspace, inner)).isEqualTo(workspace.resolve("orders-service"));
  }

  @Test
  void notYetExistingPath_isCheckedThroughItsNearestExistingParent() {
    assertThat(WorkspaceFolderPicker.requireInside(workspace, workspace.resolve("orders-service/new/file.yaml")))
        .isEqualTo(workspace.resolve("orders-service/new/file.yaml"));
    assertOutside(outside.resolve("new/file.yaml"));
  }

  @Test
  void isInside_mirrorsRequireInside() {
    assertThat(WorkspaceFolderPicker.isInside(workspace, workspace.resolve("orders-service"))).isTrue();
    assertThat(WorkspaceFolderPicker.isInside(workspace, outside)).isFalse();
  }

  private void assertOutside(Path candidate) {
    assertThatThrownBy(() -> WorkspaceFolderPicker.requireInside(workspace, candidate))
        .isInstanceOf(CoreException.class)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(ErrorCode.PATH_OUTSIDE_ROOT));
  }
}
