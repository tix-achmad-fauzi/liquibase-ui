package io.github.liquibaseui.app.view.overview;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import io.github.liquibaseui.app.presentation.MatrixCellView;
import io.github.liquibaseui.app.presentation.MatrixRowView;
import io.github.liquibaseui.app.ui.Panel;
import io.github.liquibaseui.app.ui.StatusChip;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.DatabaseStateReader.HistoryEntry;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Optional;

/**
 * Details of one matrix cell: the changeset, its state in the environment, and that environment's
 * {@code DATABASECHANGELOG} row (when it was executed, the deployment id, the stored checksum next
 * to the changelog's). Hidden until a cell is clicked; then a 380px sheet at the right edge of the
 * window ({@code lbui-sheet}) with a close button.
 */
class CellDetail extends Composite<Panel> {

  CellDetail() {
    getContent().setId("cell-detail");
    getContent().addClassNames("lbui-cell-detail", "lbui-sheet");
    getContent().setVisible(false);
  }

  void hide() {
    getContent().setVisible(false);
  }

  void show(OverviewModel model, MatrixRowView row, String environmentName) {
    Panel card = getContent();
    card.removeAll();
    Optional<NormalizedChangeset> changeset = model.changeset(row);
    Optional<EnvironmentStatus> environment = model.environment(environmentName);
    card.setTitle(changeset.map(value -> value.key().id()).orElse(row.changesetKeyDisplay()));
    StatusChip chip = new StatusChip(StatusChip.Kind.fromState(
        row.cell(environmentName).map(MatrixCellView::state).orElse(null)));
    Button close = new Button(VaadinIcon.CLOSE_SMALL.create(), event -> hide());
    close.setId("cell-detail-close");
    close.addThemeVariants(ButtonVariant.AURA_TERTIARY);
    close.setAriaLabel(getTranslation("overview.detail.close"));
    card.setActions(new HorizontalLayout(chip, close));
    Paragraph eyebrow = line("cell-detail-environment", getTranslation("overview.detail.environment", environmentName));
    eyebrow.addClassName("lbui-eyebrow");
    card.add(eyebrow);
    changeset.ifPresent(value -> card.add(line("cell-detail-origin", getTranslation("overview.matrix.origin",
        value.key().path().toString().replace('\\', '/'), value.key().author()))));
    if (environment.isEmpty() || !environment.get().available()) {
      card.add(line("cell-detail-row", getTranslation("overview.detail.unavailable")));
    } else {
      changeset.map(NormalizedChangeset::key).ifPresent(key -> addRow(card, environment.get(), key, changeset.get()));
    }
    card.setVisible(true);
  }

  private void addRow(Panel card, EnvironmentStatus environment, ChangesetKey key, NormalizedChangeset changeset) {
    Optional<ChangesetStatus> status = environment.status(key);
    if (status.isEmpty()) {
      card.add(line("cell-detail-row", getTranslation("overview.detail.noRow")));
      return;
    }
    Optional<HistoryEntry> history = environment.historyOf(key);
    card.add(line("cell-detail-row", getTranslation("overview.detail.row",
        history.map(entry -> entry.executedAt() == null ? "—" : format(entry)).orElse("—"),
        history.map(HistoryEntry::deploymentId).filter(id -> id != null && !id.isBlank()).orElse("—"))));
    card.add(line("cell-detail-checksum", getTranslation("overview.detail.checksums",
        checksum(status.get().checksum()), checksum(changeset.checksum()))));
  }

  private String format(HistoryEntry entry) {
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(getLocale())
        .withZone(ZoneId.systemDefault())
        .format(entry.executedAt());
  }

  private static String checksum(Checksum checksum) {
    return checksum == null ? "—" : checksum.value();
  }

  private static Paragraph line(String id, String text) {
    Paragraph paragraph = new Paragraph(text);
    paragraph.setId(id);
    paragraph.addClassName("lbui-panel-row");
    return paragraph;
  }
}
