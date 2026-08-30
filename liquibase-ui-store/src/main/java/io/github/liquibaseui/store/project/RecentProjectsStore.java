package io.github.liquibaseui.store.project;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

final class RecentProjectsStore {

  private static final int MAX_RECENTS = 20;

  private final Path recentsFile;

  RecentProjectsStore(Path appHome) {
    this.recentsFile = Objects.requireNonNull(appHome, "appHome is required").resolve("recent-projects.txt");
  }

  List<Path> read() {
    if (!Files.exists(recentsFile)) {
      return List.of();
    }
    try {
      List<String> lines = Files.readAllLines(recentsFile, StandardCharsets.UTF_8);
      List<Path> result = new ArrayList<>();
      for (String line : lines) {
        String value = line.trim();
        if (!value.isEmpty()) {
          result.add(Path.of(value));
        }
      }
      return List.copyOf(result);
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to read recent projects", exception);
    }
  }

  void touch(Path rootPath) {
    Objects.requireNonNull(rootPath, "rootPath is required");
    Path normalized = rootPath.toAbsolutePath().normalize();
    Set<Path> ordered = new LinkedHashSet<>();
    ordered.add(normalized);
    ordered.addAll(read());

    List<String> lines = ordered.stream()
        .limit(MAX_RECENTS)
        .map(path -> path.toAbsolutePath().normalize().toString())
        .toList();

    try {
      Files.createDirectories(recentsFile.getParent());
      Files.write(
          recentsFile,
          lines,
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING,
          StandardOpenOption.WRITE
      );
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to write recent projects", exception);
    }
  }
}
