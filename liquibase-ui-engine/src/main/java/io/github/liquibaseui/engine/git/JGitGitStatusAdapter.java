package io.github.liquibaseui.engine.git;

import io.github.liquibaseui.core.port.GitStatusPort;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.Status;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;

public class JGitGitStatusAdapter implements GitStatusPort {

  @Override
  public Optional<String> currentBranch(Path projectRoot) {
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    try (Repository repository = openRepository(projectRoot)) {
      if (repository == null || repository.isBare()) {
        return Optional.empty();
      }
      return Optional.ofNullable(repository.getBranch()).filter(value -> !value.isBlank());
    } catch (IOException exception) {
      return Optional.empty();
    }
  }

  @Override
  public int uncommittedCount(Path projectRoot, List<Path> scopedPaths) {
    return status(projectRoot, scopedPaths).uncommittedCount();
  }

  @Override
  public boolean isDirty(Path projectRoot, List<Path> scopedPaths) {
    return status(projectRoot, scopedPaths).dirty();
  }

  @Override
  public GitStatus status(Path projectRoot, List<Path> scopedPaths) {
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    Objects.requireNonNull(scopedPaths, "scopedPaths are required");

    try (Repository repository = openRepository(projectRoot)) {
      if (repository == null || repository.isBare() || repository.getWorkTree() == null) {
        return new GitStatus(Optional.empty(), 0, false);
      }

      Path repositoryRoot = repository.getWorkTree().toPath().toAbsolutePath().normalize();
      Set<Path> scopes = normalizedScopes(projectRoot, scopedPaths);
      Set<Path> changedPaths = changedPaths(repositoryRoot, repository);
      long scopedCount = changedPaths.stream().filter(path -> inScope(path, scopes)).count();
      int uncommittedCount = Math.toIntExact(scopedCount);
      return new GitStatus(
          Optional.ofNullable(repository.getBranch()).filter(value -> !value.isBlank()),
          uncommittedCount,
          uncommittedCount > 0
      );
    } catch (IOException | GitAPIException exception) {
      return new GitStatus(Optional.empty(), 0, false);
    }
  }

  private static Repository openRepository(Path projectRoot) throws IOException {
    Path absoluteProjectRoot = projectRoot.toAbsolutePath().normalize();
    FileRepositoryBuilder builder = new FileRepositoryBuilder().findGitDir(absoluteProjectRoot.toFile());
    if (builder.getGitDir() == null) {
      return null;
    }
    return builder.build();
  }

  private static Set<Path> changedPaths(Path repositoryRoot, Repository repository) throws GitAPIException {
    try (Git git = new Git(repository)) {
      Status status = git.status().call();
      Set<String> changedEntries = new LinkedHashSet<>();
      changedEntries.addAll(status.getAdded());
      changedEntries.addAll(status.getChanged());
      changedEntries.addAll(status.getRemoved());
      changedEntries.addAll(status.getMissing());
      changedEntries.addAll(status.getModified());
      changedEntries.addAll(status.getUntracked());
      changedEntries.addAll(status.getConflicting());
      changedEntries.addAll(status.getUntrackedFolders());
      return changedEntries.stream()
          .map(path -> repositoryRoot.resolve(path.replace('/', File.separatorChar)).normalize())
          .collect(Collectors.toCollection(LinkedHashSet::new));
    }
  }

  private static Set<Path> normalizedScopes(Path projectRoot, List<Path> scopedPaths) {
    if (scopedPaths.isEmpty()) {
      return Set.of();
    }
    Path normalizedProjectRoot = projectRoot.toAbsolutePath().normalize();
    return scopedPaths.stream()
        .filter(Objects::nonNull)
        .map(path -> path.isAbsolute() ? path.normalize() : normalizedProjectRoot.resolve(path).normalize())
        .collect(Collectors.toUnmodifiableSet());
  }

  private static boolean inScope(Path changedPath, Set<Path> scopes) {
    if (scopes.isEmpty()) {
      return true;
    }
    for (Path scope : scopes) {
      if (changedPath.startsWith(scope)) {
        return true;
      }
    }
    return false;
  }
}
