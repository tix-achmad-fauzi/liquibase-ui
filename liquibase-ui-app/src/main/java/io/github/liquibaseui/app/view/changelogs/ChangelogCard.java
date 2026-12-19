package io.github.liquibaseui.app.view.changelogs;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import io.github.liquibaseui.app.service.ChangesetDeletionService.Blocker;
import io.github.liquibaseui.app.service.ChangesetDeletionService.StreamDeletability;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.view.changelogs.ChangelogStream.Kind;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * One changelog stream (mockup 2): a promotion-gated or free-running badge, the tracking table, a
 * validation banner, and the changesets in execution order. A row has a Delete action only once
 * {@link #showDeletability} says the changeset is pending everywhere and can be removed.
 *
 * <p>Each row shows the id, an {@code extension} badge for a change type from an extension jar, a
 * hint (rollback for DDL, contexts for DML), and "author · file · checksum".
 */
class ChangelogCard extends Composite<Panel> {

  static final String ROW_COLUMN = "changeset";

  private final Kind kind;
  private final Span path = new Span();
  private final Badge state = new Badge();
  private final Paragraph banner = new Paragraph();
  private final Grid<NormalizedChangeset> grid = new Grid<>();
  private final Div blocked = new Div();
  private final Consumer<ChangesetKey> onDelete;
  private Set<ChangesetKey> deletable = Set.of();
  private Set<ChangesetKey> notDeletable = Set.of();

  ChangelogCard(Kind kind, Consumer<ChangesetKey> onDelete) {
    this.kind = kind;
    this.onDelete = onDelete;
    Panel card = getContent();
    card.setId("changelog-" + kind.id());
    Badge mode = new Badge(getTranslation(kind.gated() ? "changelogs.gated" : "changelogs.free"));
    if (!kind.gated()) {
      mode.addThemeVariants(BadgeVariant.SUCCESS);
    }
    mode.setId("changelog-" + kind.id() + "-mode");
    path.setId("changelog-" + kind.id() + "-path");
    path.addClassNames("lbui-mono", "lbui-changelog-path");
    Div title = new Div(path, mode);
    title.addClassName("lbui-changelog-title");
    card.getContent().setTitle(title);
    banner.setId("changelog-" + kind.id() + "-validation");
    state.setId("changelog-" + kind.id() + "-state");
    HorizontalLayout validation = new HorizontalLayout(state, banner);
    validation.setAlignItems(HorizontalLayout.Alignment.CENTER);
    validation.addClassNames("lbui-panel-row", "lbui-changelog-validation");
    grid.setId("changelog-" + kind.id() + "-grid");
    grid.addClassNames("lbui-table", "lbui-table--headless");
    grid.setAriaLabel(getTranslation("changelogs.changeset"));
    grid.setAllRowsVisible(true);
    grid.setEmptyStateText(getTranslation("changelogs.empty"));
    grid.addColumn(new ComponentRenderer<>(this::row)).setKey(ROW_COLUMN)
        .setHeader(getTranslation("changelogs.changeset"));
    blocked.setVisible(false);
    card.add(validation, blocked, grid);
  }

  /** Shows the changelog; no row can be deleted until {@link #showDeletability}. */
  void show(ChangelogStream stream) {
    deletable = Set.of();
    notDeletable = Set.of();
    blocked.removeAll();
    blocked.setVisible(false);
    Panel card = getContent();
    path.setText(stream.root().map(ChangelogCard::folder).orElse(kind.id() + "/"));
    card.setSubtitle(getTranslation("changelogs.subtitle." + kind.id(), kind.trackingTable(),
        stream.root().map(ChangelogCard::slashed).orElse("—")));
    state.removeThemeVariants(BadgeVariant.SUCCESS, BadgeVariant.ERROR, BadgeVariant.CONTRAST);
    if (stream.root().isEmpty()) {
      state.setText(getTranslation("changelogs.state.absent"));
      state.addThemeVariants(BadgeVariant.CONTRAST);
      banner.setText(getTranslation("changelogs.absent." + kind.id()));
    } else if (stream.failure().isPresent()) {
      state.setText(getTranslation("changelogs.state.invalid"));
      state.addThemeVariants(BadgeVariant.ERROR);
      banner.setText(getTranslation("error." + stream.failure().get().name()));
    } else {
      state.setText(getTranslation("changelogs.state.valid"));
      state.addThemeVariants(BadgeVariant.SUCCESS);
      banner.setText(getTranslation("changelogs.valid", stream.changesets().size()));
    }
    grid.setVisible(stream.valid());
    grid.setItems(stream.changesets());
  }

  /** Adds the row actions, or says which environment could not be read. */
  void showDeletability(StreamDeletability deletability) {
    deletable = deletability.deletable();
    notDeletable = deletability.notDeletable();
    blocked.removeAll();
    deletability.blocker().ifPresent(this::showBlocker);
    blocked.setVisible(deletability.blocker().isPresent());
    grid.getDataProvider().refreshAll();
  }

  private void showBlocker(Blocker blocker) {
    Banner warning = new Banner(Banner.Kind.WARNING, getTranslation("changelogs.delete.unavailable",
        blocker.environmentName(), getTranslation("error." + blocker.code().name())));
    warning.setId("changelog-" + kind.id() + "-delete-unavailable");
    blocked.add(warning);
  }

  Grid<NormalizedChangeset> grid() {
    return grid;
  }

  private Div row(NormalizedChangeset changeset) {
    Span id = new Span(changeset.key().id());
    id.addClassName("lbui-mono");
    HorizontalLayout heading = new HorizontalLayout(id);
    heading.setPadding(false);
    heading.setAlignItems(HorizontalLayout.Alignment.CENTER);
    if (changeset.extensionChangeType()) {
      Badge extension = new Badge(getTranslation("changelogs.extension"));
      extension.addThemeVariants(BadgeVariant.CONTRAST);
      extension.getElement().setAttribute("title", getTranslation("changelogs.extension.tooltip", changeset.changeType()));
      heading.add(extension);
    }
    Span hint = new Span(hint(changeset));
    hint.addClassName("lbui-changelog-hint");
    hint.getElement().setAttribute("data-hint", kind.gated() && !changeset.rollbackAvailable() ? "warning" : "info");
    heading.addToEnd(hint);
    if (deletable.contains(changeset.key())) {
      heading.addToEnd(deleteButton(changeset.key()));
    }
    heading.setWidthFull();
    Span meta = new Span(getTranslation("changelogs.meta", changeset.key().author(),
        slashed(changeset.key().path()), changeset.checksum().value()));
    meta.addClassName("lbui-text-tertiary");
    Div cell = new Div(heading, new Div(meta));
    cell.addClassNames("lbui-changeset-cell", "lbui-changeset-cell--wrap");
    if (notDeletable.contains(changeset.key())) {
      cell.getElement().setAttribute("title", getTranslation("changelogs.delete.notDeletable"));
    }
    return cell;
  }

  private Button deleteButton(ChangesetKey key) {
    Button delete = new Button(VaadinIcon.TRASH.create(), event -> onDelete.accept(key));
    delete.setId("changelog-" + kind.id() + "-delete-" + key.id());
    delete.addThemeVariants(ButtonVariant.ERROR);
    delete.addClassName("lbui-delete-button");
    delete.setAriaLabel(getTranslation("changelogs.delete.action", key.id()));
    return delete;
  }

  private String hint(NormalizedChangeset changeset) {
    if (kind.gated()) {
      return getTranslation(changeset.rollbackAvailable() ? "changelogs.rollback.defined" : "changelogs.rollback.none");
    }
    Set<String> contexts = contexts(changeset);
    return contexts.isEmpty()
        ? getTranslation("changelogs.contexts.any")
        : getTranslation("changelogs.contexts", String.join(", ", contexts));
  }

  /**
   * The context names of a changeset. The engine passes Liquibase's context expression text, which
   * is {@code "()"} for no contexts and may wrap names in parentheses.
   */
  static Set<String> contexts(NormalizedChangeset changeset) {
    Set<String> names = new TreeSet<>();
    for (String expression : changeset.contexts()) {
      for (String part : expression.split(",")) {
        String name = part.replace("(", "").replace(")", "").trim();
        if (!name.isEmpty()) {
          names.add(name);
        }
      }
    }
    return names;
  }

  /** The folder holding the root changelog, as "ddl/"; the file name when it sits at the project root. */
  private static String folder(Path root) {
    Path parent = root.getParent();
    return parent == null ? slashed(root) : slashed(parent) + "/";
  }

  private static String slashed(Path path) {
    return path.toString().replace('\\', '/');
  }
}
