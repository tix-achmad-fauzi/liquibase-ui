package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.data.provider.hierarchy.AbstractBackEndHierarchicalDataProvider;
import com.vaadin.flow.data.provider.hierarchy.HierarchicalQuery;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Server-side folder picker confined to the workspace root (docs/v7/TECH.md §10, AC9).
 *
 * <p>A dialog with a lazy {@link TreeGrid} of the directories under the root. Hidden folders are
 * shown greyed; folders (or symlinks) whose real path lies outside the root are not listed at all.
 * The chosen folder is checked again with {@link #requireInside} before it is handed to the
 * caller, so a folder swapped for an escaping symlink after listing is still rejected.
 *
 * <p>Listing a directory is local file-system metadata, cheap enough for the request thread; the
 * project itself is opened by the caller through {@code BackgroundTasks}.
 */
public class WorkspaceFolderPicker extends Dialog {

  /** File name that marks a folder as a liquibase-ui project. */
  public static final String DESCRIPTOR_NAME = "liquibase-ui.yaml";

  private final Path root;
  private final TreeGrid<Path> tree = new TreeGrid<>();
  private final Button select = new Button();

  /**
   * @param workspaceRoot the configured workspace root
   * @param onSelected receives the real path of the chosen folder, already checked to be inside
   *     the root; the dialog closes first
   */
  public WorkspaceFolderPicker(Path workspaceRoot, Consumer<Path> onSelected) {
    this.root = realPath(Objects.requireNonNull(workspaceRoot, "workspaceRoot is required"));
    Objects.requireNonNull(onSelected, "onSelected is required");
    setId("workspace-folder-picker");
    setHeaderTitle(getTranslation("folderPicker.title"));
    setWidth("min(40rem, 95vw)");
    setHeight("min(32rem, 85vh)");

    tree.setId("workspace-folder-tree");
    tree.addHierarchyColumn(folder -> folder.getFileName().toString())
        .setHeader(getTranslation("folderPicker.folder"))
        .setFlexGrow(1);
    tree.addColumn(folder -> isProject(folder) ? getTranslation("folderPicker.projectMarker") : "")
        .setHeader(getTranslation("folderPicker.project"))
        .setAutoWidth(true)
        .setFlexGrow(0);
    tree.setPartNameGenerator(folder -> isHidden(folder) ? "lbui-hidden-folder" : null);
    tree.setSelectionMode(Grid.SelectionMode.SINGLE);
    tree.setDataProvider(new FolderProvider());
    tree.setSizeFull();
    tree.addSelectionListener(event -> select.setEnabled(event.getFirstSelectedItem().isPresent()));
    add(tree);

    select.setId("workspace-folder-select");
    select.setText(getTranslation("folderPicker.select"));
    select.addThemeVariants(ButtonVariant.AURA_PRIMARY);
    select.setEnabled(false);
    select.addClickListener(event -> tree.getSelectedItems().stream().findFirst().ifPresent(folder -> {
      Path chosen = requireInside(root, folder);
      close();
      onSelected.accept(chosen);
    }));
    Button cancel = new Button(getTranslation("folderPicker.cancel"), event -> close());
    cancel.setId("workspace-folder-cancel");
    getFooter().add(cancel, select);
  }

  /** The tree, for tests and callers that preselect a folder. */
  public TreeGrid<Path> tree() {
    return tree;
  }

  /**
   * The real path of {@code candidate}, which must lie inside the real {@code root}; otherwise
   * {@code CoreException(PATH_OUTSIDE_ROOT)}. Relative candidates resolve against the root. For a
   * path that does not exist yet, its nearest existing parent is checked.
   */
  public static Path requireInside(Path root, Path candidate) {
    Objects.requireNonNull(root, "root is required");
    Objects.requireNonNull(candidate, "candidate is required");
    Path realRoot = realPath(root);
    Path absolute = candidate.isAbsolute() ? candidate : realRoot.resolve(candidate);
    Path real = realOrNearestExisting(absolute.normalize());
    if (real == null || !real.startsWith(realRoot)) {
      throw new CoreException(ErrorCode.PATH_OUTSIDE_ROOT, "Path is outside the allowed root");
    }
    return real;
  }

  /** Whether {@code candidate} resolves inside {@code root}. */
  public static boolean isInside(Path root, Path candidate) {
    try {
      requireInside(root, candidate);
      return true;
    } catch (CoreException exception) {
      return false;
    }
  }

  static boolean isProject(Path folder) {
    return Files.isRegularFile(folder.resolve(DESCRIPTOR_NAME));
  }

  private static boolean isHidden(Path folder) {
    Path name = folder.getFileName();
    return name != null && name.toString().startsWith(".");
  }

  private List<Path> children(Path parent) {
    List<Path> result = new ArrayList<>();
    try (DirectoryStream<Path> entries = Files.newDirectoryStream(parent)) {
      for (Path entry : entries) {
        if (Files.isDirectory(entry) && isInside(root, entry)) {
          result.add(entry);
        }
      }
    } catch (IOException | SecurityException exception) {
      return List.of();
    }
    result.sort(Comparator.comparing((Path folder) -> isHidden(folder))
        .thenComparing(folder -> folder.getFileName().toString().toLowerCase(Locale.ROOT)));
    return result;
  }

  private static Path realPath(Path path) {
    try {
      return path.toRealPath();
    } catch (IOException exception) {
      throw new UncheckedIOException("Workspace root is not readable", exception);
    }
  }

  private static Path realOrNearestExisting(Path path) {
    Path current = path;
    List<Path> missing = new ArrayList<>();
    while (current != null) {
      try {
        Path real = current.toRealPath();
        for (int i = missing.size() - 1; i >= 0; i--) {
          real = real.resolve(missing.get(i));
        }
        return real.normalize();
      } catch (IOException exception) {
        Path name = current.getFileName();
        if (name == null) {
          return null;
        }
        missing.add(name);
        current = current.getParent();
      }
    }
    return null;
  }

  /** Lazily lists sub-directories; the root's children are the top level. */
  private final class FolderProvider extends AbstractBackEndHierarchicalDataProvider<Path, Void> {

    @Override
    public int getChildCount(HierarchicalQuery<Path, Void> query) {
      return children(parentOf(query)).size();
    }

    @Override
    public boolean hasChildren(Path folder) {
      return !children(folder).isEmpty();
    }

    @Override
    protected Stream<Path> fetchChildrenFromBackEnd(HierarchicalQuery<Path, Void> query) {
      return children(parentOf(query)).stream().skip(query.getOffset()).limit(query.getLimit());
    }

    private Path parentOf(HierarchicalQuery<Path, Void> query) {
      return Optional.ofNullable(query.getParent()).orElse(root);
    }
  }
}
