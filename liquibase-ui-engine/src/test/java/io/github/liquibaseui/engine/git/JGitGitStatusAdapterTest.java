package io.github.liquibaseui.engine.git;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JGitGitStatusAdapterTest {

  @TempDir
  Path tempDir;

  private final JGitGitStatusAdapter adapter = new JGitGitStatusAdapter();

  @Test
  void currentBranch_whenGitRepositoryExists_returnsBranchName() throws Exception {
    Path projectRoot = tempDir.resolve("repo");
    try (Git git = Git.init().setDirectory(projectRoot.toFile()).setInitialBranch("main").call()) {
      write(projectRoot.resolve("changelog/master.yaml"), "databaseChangeLog: []\n");
      git.add().addFilepattern(".").call();
      git.commit().setMessage("initial commit").setAuthor("test", "test@example.com").setSign(false).call();
    }

    assertThat(adapter.currentBranch(projectRoot)).contains("main");
  }

  @Test
  void uncommittedCount_whenScopedToChangelogPaths_countsOnlyScopedChanges() throws Exception {
    Path projectRoot = tempDir.resolve("repo");
    try (Git git = Git.init().setDirectory(projectRoot.toFile()).setInitialBranch("main").call()) {
      write(projectRoot.resolve("changelog/master.yaml"), "databaseChangeLog: []\n");
      write(projectRoot.resolve("README.md"), "hello\n");
      git.add().addFilepattern(".").call();
      git.commit().setMessage("initial commit").setAuthor("test", "test@example.com").setSign(false).call();

      write(projectRoot.resolve("changelog/master.yaml"), "databaseChangeLog:\n  - include: 001.xml\n");
      write(projectRoot.resolve("changelog/001.xml"), "<databaseChangeLog/>\n");
      write(projectRoot.resolve("README.md"), "updated\n");
    }

    int scopedCount = adapter.uncommittedCount(projectRoot, List.of(projectRoot.resolve("changelog")));
    int fullCount = adapter.uncommittedCount(projectRoot, List.of());

    assertThat(scopedCount).isEqualTo(2);
    assertThat(fullCount).isEqualTo(3);
    assertThat(adapter.isDirty(projectRoot, List.of(projectRoot.resolve("changelog")))).isTrue();
  }

  @Test
  void status_whenDirectoryIsNotGitRepository_returnsHiddenBadgeState() {
    Path projectRoot = tempDir.resolve("not-a-repo");
    var status = adapter.status(projectRoot, List.of(projectRoot.resolve("changelog")));

    assertThat(status.branch()).isEmpty();
    assertThat(status.uncommittedCount()).isZero();
    assertThat(status.dirty()).isFalse();
  }

  private static void write(Path file, String content) throws IOException {
    if (file.getParent() != null) {
      Files.createDirectories(file.getParent());
    }
    Files.writeString(file, content);
  }
}
