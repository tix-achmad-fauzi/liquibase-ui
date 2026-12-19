package io.github.liquibaseui.app.view.overview;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import io.github.liquibaseui.app.presentation.MatrixCellView;
import io.github.liquibaseui.app.presentation.MatrixRowView;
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
 * Details of one matrix cell, as the design's right-hand sheet: the environment eyebrow above the
 * mono changeset id with a bordered close button, the state chip, the origin, then either a note
 * (environment unreadable, no row) or a bordered table of that environment's
 * {@code DATABASECHANGELOG} row: executed, deployment, the stored checksum and the changelog's.
 * Hidden until a cell is clicked.
 */
class CellDetail extends Composite<Card> {

  CellDetail() {
    getContent().setId("cell-detail");
    getContent().addClassNames("lbui-panel", "lbui-cell-detail", "lbui-sheet");
    getContent().setVisible(false);
  }

  void hide() {
    getContent().setVisible(false);
  }

  void show(OverviewModel model, MatrixRowView row, String environmentName) {
    Card card = getContent();
    card.removeAll();
    Optional<NormalizedChangeset> changeset = model.changeset(row);
    Optional<EnvironmentStatus> environment = model.environment(environmentName);
    card.setTitle(title(environmentName, changeset.map(value -> value.key().id()).orElse(row.changesetKeyDisplay())));
    card.setHeaderSuffix(closeButton());
    StatusChip chip = new StatusChip(StatusChip.Kind.fromState(
        row.cell(environmentName).map(MatrixCellView::state).orElse(null)));
    Div chipLine = new Div(chip);
    chipLine.addClassName("lbui-sheet-chip");
    card.add(chipLine);
    changeset.ifPresent(value -> card.add(line("cell-detail-origin", getTranslation("overview.matrix.origin",
        value.key().path().toString().replace('\\', '/'), value.key().author()))));
    if (environment.isEmpty() || !environment.get().available()) {
      card.add(line("cell-detail-row", getTranslation("overview.detail.unavailable")));
    } else {
      changeset.map(NormalizedChangeset::key).ifPresent(key -> addRow(card, environment.get(), key, changeset.get()));
    }
    card.setVisible(true);
  }

  private Div title(String environmentName, String changesetId) {
    Span eyebrow = new Span(getTranslation("overview.detail.environment", environmentName));
    eyebrow.setId("cell-detail-environment");
    eyebrow.addClassName("lbui-eyebrow");
    Span id = new Span(changesetId);
    id.setId("cell-detail-id");
    id.addClassNames("lbui-mono", "lbui-sheet-id");
    Div title = new Div(eyebrow, id);
    title.addClassName("lbui-sheet-title");
    return title;
  }

  private Button closeButton() {
    Button close = new Button(VaadinIcon.CLOSE_SMALL.create(), event -> hide());
    close.setId("cell-detail-close");
    close.addClassName("lbui-sheet-close");
    close.setAriaLabel(getTranslation("overview.detail.close"));
    return close;
  }

  private void addRow(Card card, EnvironmentStatus environment, ChangesetKey key, NormalizedChangeset changeset) {
    Optional<ChangesetStatus> status = environment.status(key);
    if (status.isEmpty()) {
      card.add(line("cell-detail-row", getTranslation("overview.detail.noRow")));
      return;
    }
    Optional<HistoryEntry> history = environment.historyOf(key);
    Span heading = new Span(getTranslation("overview.detail.rowTitle"));
    heading.addClassName("lbui-detail-table-title");
    Div table = new Div(heading,
        tableRow("cell-detail-executed", "overview.detail.executed",
            history.map(entry -> entry.executedAt() == null ? "—" : format(entry)).orElse("—")),
        tableRow("cell-detail-deployment", "overview.detail.deployment",
            history.map(HistoryEntry::deploymentId).filter(id -> id != null && !id.isBlank()).orElse("—")),
        tableRow("cell-detail-checksum", "overview.detail.checksumDatabase", checksum(status.get().checksum())),
        tableRow("cell-detail-checksum-changelog", "overview.detail.checksumChangelog",
            checksum(changeset.checksum())));
    table.setId("cell-detail-row");
    table.addClassName("lbui-detail-table");
    card.add(table);
  }

  private Div tableRow(String id, String labelKey, String value) {
    Span label = new Span(getTranslation(labelKey));
    label.addClassName("lbui-detail-label");
    Span text = new Span(value);
    text.addClassNames("lbui-detail-value", "lbui-mono");
    Div row = new Div(label, text);
    row.setId(id);
    row.addClassName("lbui-detail-row");
    return row;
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
    paragraph.addClassName("lbui-sheet-line");
    return paragraph;
  }
}
