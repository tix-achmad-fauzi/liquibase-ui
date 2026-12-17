package io.github.liquibaseui.store.project;

import io.github.liquibaseui.core.domain.project.ChangelogFormat;
import io.github.liquibaseui.core.domain.project.ProjectScaffold;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ProjectScaffolder;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes the file skeleton of a new project (docs/v10/PLAN.md): masters without changesets and one
 * example changeset per stream, all into a hidden temp folder that is then moved into place in one
 * step. The descriptor ({@code liquibase-ui.yaml}) is not written here.
 *
 * <p>Templates are classpath resources under {@code scaffold/<format>/} with {@code ${changesetId}},
 * {@code ${author}} and {@code ${exampleFile}} placeholders, filled in a single pass after escaping
 * for the target format. No template engine.
 */
public class ProjectSkeletonWriter implements ProjectScaffolder {

  private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{(changesetId|author|exampleFile)}");
  private static final String TEMPLATE_ROOT = "scaffold/";

  private final Function<String, String> templateLoader;
  private final Set<Path> createdRoots = ConcurrentHashMap.newKeySet();

  public ProjectSkeletonWriter() {
    this(ProjectSkeletonWriter::loadClasspathTemplate);
  }

  /** For tests: {@code templateLoader} maps a resource path such as {@code scaffold/yaml/master.yaml} to its text. */
  ProjectSkeletonWriter(Function<String, String> templateLoader) {
    this.templateLoader = Objects.requireNonNull(templateLoader, "templateLoader is required");
  }

  @Override
  public Path writeSkeleton(Path workspaceRoot, ProjectScaffold scaffold) {
    Objects.requireNonNull(workspaceRoot, "workspaceRoot is required");
    Objects.requireNonNull(scaffold, "scaffold is required");

    Path realWorkspace = realWorkspace(workspaceRoot);
    Path target = realWorkspace.resolve(scaffold.directoryName()).normalize();
    if (!realWorkspace.equals(target.getParent())) {
      throw new CoreException(ErrorCode.PATH_OUTSIDE_ROOT, "Project directory must be directly under the workspace root");
    }
    if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
      throw alreadyExists(scaffold.directoryName());
    }

    Path temp = realWorkspace.resolve("." + scaffold.directoryName() + ".tmp-" + UUID.randomUUID());
    boolean moved = false;
    try {
      Files.createDirectory(temp);
      render(temp, scaffold, "ddl");
      render(temp, scaffold, "dml");
      moveIntoPlace(temp, target, scaffold.directoryName());
      moved = true;
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR,
          "Could not create project '" + scaffold.directoryName() + "'", exception);
    } finally {
      if (!moved) {
        deleteQuietly(temp);
      }
    }

    Path projectRoot = realPath(target);
    createdRoots.add(projectRoot);
    return projectRoot;
  }

  @Override
  public void discard(Path workspaceRoot, Path projectRoot) {
    Objects.requireNonNull(workspaceRoot, "workspaceRoot is required");
    Objects.requireNonNull(projectRoot, "projectRoot is required");

    Path realWorkspace = realWorkspace(workspaceRoot);
    Path realRoot = realPath(projectRoot);
    if (!realWorkspace.equals(realRoot.getParent())) {
      throw new CoreException(ErrorCode.PATH_OUTSIDE_ROOT, "Project to discard is not directly under the workspace root");
    }
    if (!createdRoots.remove(realRoot)) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Only a project created by this writer can be discarded");
    }
    try {
      deleteTree(realRoot);
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Could not remove project folder", exception);
    }
  }

  private void render(Path projectRoot, ProjectScaffold scaffold, String stream) throws IOException {
    ChangelogFormat format = scaffold.format();
    Path master = stream.equals("ddl") ? scaffold.ddlMaster() : scaffold.dmlMaster();
    Path example = stream.equals("ddl") ? scaffold.ddlExample() : scaffold.dmlExample();
    Map<String, String> values = Map.of(
        "changesetId", ProjectScaffold.exampleChangesetId(stream),
        "author", escapeAuthor(scaffold.author(), format),
        "exampleFile", example.getFileName().toString()
    );
    String folder = TEMPLATE_ROOT + format.name().toLowerCase(java.util.Locale.ROOT) + "/";
    write(projectRoot.resolve(master), fill(templateLoader.apply(folder + "master." + format.masterExtension()), values));
    write(projectRoot.resolve(example), fill(templateLoader.apply(folder + "example." + format.exampleExtension()), values));
  }

  private static void write(Path file, String content) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, content, StandardCharsets.UTF_8);
  }

  private static String fill(String template, Map<String, String> values) {
    Matcher matcher = PLACEHOLDER.matcher(template);
    StringBuilder result = new StringBuilder();
    while (matcher.find()) {
      matcher.appendReplacement(result, Matcher.quoteReplacement(values.get(matcher.group(1))));
    }
    matcher.appendTail(result);
    return result.toString();
  }

  /** XML attribute escaping, YAML double-quoted scalar escaping; SQL headers take the validated author as is. */
  static String escapeAuthor(String author, ChangelogFormat format) {
    return switch (format) {
      case XML -> escapeXmlAttribute(author);
      case YAML -> escapeYamlDoubleQuoted(author);
      case SQL -> author;
    };
  }

  private static String escapeXmlAttribute(String value) {
    StringBuilder out = new StringBuilder(value.length() + 8);
    value.codePoints().forEach(cp -> {
      switch (cp) {
        case '&' -> out.append("&amp;");
        case '<' -> out.append("&lt;");
        case '>' -> out.append("&gt;");
        case '"' -> out.append("&quot;");
        case '\'' -> out.append("&apos;");
        case '\t' -> out.append("&#9;");
        default -> {
          if (cp < 0x20 || cp == 0xFFFE || cp == 0xFFFF || (cp >= 0xD800 && cp <= 0xDFFF)) {
            throw new CoreException(ErrorCode.VALIDATION_FAILED, "Author contains a character that XML cannot hold");
          }
          out.appendCodePoint(cp);
        }
      }
    });
    return out.toString();
  }

  private static String escapeYamlDoubleQuoted(String value) {
    StringBuilder out = new StringBuilder(value.length() + 8);
    value.codePoints().forEach(cp -> {
      if (cp == '\\') {
        out.append("\\\\");
      } else if (cp == '"') {
        out.append("\\\"");
      } else if (cp < 0x20 || (cp >= 0x7F && cp <= 0x9F)) {
        out.append(String.format("\\u%04x", cp));
      } else {
        out.appendCodePoint(cp);
      }
    });
    return out.toString();
  }

  private static void moveIntoPlace(Path temp, Path target, String name) throws IOException {
    try {
      try {
        Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException unsupported) {
        Files.move(temp, target);
      }
    } catch (FileAlreadyExistsException exists) {
      throw alreadyExists(name);
    } catch (IOException failure) {
      if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
        throw alreadyExists(name);
      }
      throw failure;
    }
  }

  private static CoreException alreadyExists(String name) {
    return new CoreException(ErrorCode.PROJECT_ALREADY_EXISTS, "A project folder named '" + name + "' already exists");
  }

  private static Path realWorkspace(Path workspaceRoot) {
    if (!Files.isDirectory(workspaceRoot)) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Workspace root is not a directory");
    }
    return realPath(workspaceRoot);
  }

  private static Path realPath(Path path) {
    try {
      return path.toRealPath();
    } catch (IOException exception) {
      throw new CoreException(ErrorCode.UNEXPECTED_ENGINE_ERROR, "Could not resolve path " + path, exception);
    }
  }

  private static void deleteQuietly(Path folder) {
    try {
      if (Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) {
        deleteTree(folder);
      }
    } catch (IOException | RuntimeException ignored) {
      // best effort: the original failure is what the caller needs to see
    }
  }

  private static void deleteTree(Path root) throws IOException {
    Files.walkFileTree(root, new SimpleFileVisitor<>() {
      @Override
      public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
        Files.delete(file);
        return FileVisitResult.CONTINUE;
      }

      @Override
      public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
        if (exc != null) {
          throw exc;
        }
        Files.delete(dir);
        return FileVisitResult.CONTINUE;
      }
    });
  }

  private static String loadClasspathTemplate(String resource) {
    try (InputStream in = ProjectSkeletonWriter.class.getClassLoader().getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException("Missing scaffold template " + resource);
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }
}
