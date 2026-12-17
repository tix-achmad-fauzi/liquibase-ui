package io.github.liquibaseui.app.view.overview;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import io.github.liquibaseui.app.presentation.EnvironmentCardView;
import io.github.liquibaseui.app.presentation.MatrixRowMapper;
import io.github.liquibaseui.app.ui.Pill;
import io.github.liquibaseui.app.ui.StatusChip;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;

/**
 * One card per environment above the matrix (mockup 1): name, rank, protected flag, the connection
 * used, how many changesets the database has applied and when it last deployed. An environment that
 * could not be read shows UNAVAILABLE with the translated reason instead.
 */
class EnvironmentCards extends Composite<HorizontalLayout> {

  EnvironmentCards() {
    getContent().setId("environment-cards");
    getContent().addClassName("lbui-env-grid");
    getContent().setSpacing(false);
    getContent().setWidthFull();
  }

  void show(OverviewModel model) {
    HorizontalLayout layout = getContent();
    layout.removeAll();
    List<String> names = model.environments().stream().map(status -> status.environment().name()).toList();
    List<EnvironmentCardView> counts = MatrixRowMapper.environmentCards(model.rows(), names);
    for (int index = 0; index < model.environments().size(); index++) {
      Card card = card(model.environments().get(index), counts.get(index));
      layout.add(card);
      layout.setFlexGrow(1, card);
    }
  }

  private Card card(EnvironmentStatus status, EnvironmentCardView counts) {
    String name = status.environment().name();
    Card card = new Card();
    card.setId("environment-card-" + name);
    card.addClassName("lbui-env-card");
    card.setTitle(name);
    Pill rank = new Pill(getTranslation("overview.card.rank", status.environment().rank().value()));
    card.setHeaderSuffix(status.environment().protectedEnvironment() ? protectedBadge(rank) : rank);
    Paragraph connection = new Paragraph(status.connection()
        .map(DatabaseConnection::name)
        .orElseGet(() -> getTranslation("overview.card.noConnection")));
    connection.addClassName(status.connection().isPresent() ? "lbui-mono" : "lbui-text-secondary");
    card.setSubtitle(connection);
    if (status.available()) {
      Span count = new Span(String.valueOf(counts.deployedCount()));
      count.addClassName("lbui-env-count");
      Span of = new Span(getTranslation("overview.card.deployedOf", counts.knownCount()));
      of.addClassName("lbui-text-secondary");
      Paragraph deployed = new Paragraph(count, of);
      deployed.setId("environment-deployed-" + name);
      deployed.addClassName("lbui-env-deployed");
      ProgressBar progress = new ProgressBar(0, Math.max(1, counts.knownCount()), counts.deployedCount());
      progress.addClassName("lbui-progress");
      Paragraph last = new Paragraph(status.lastDeployment()
          .map(instant -> getTranslation("overview.card.lastDeployment", format(instant)))
          .orElseGet(() -> getTranslation("overview.card.neverDeployed")));
      last.addClassName("lbui-text-tertiary");
      card.add(deployed, progress, last);
    } else {
      Paragraph reason = new Paragraph(status.failure()
          .map(code -> getTranslation("error." + code.name()))
          .orElseGet(() -> getTranslation("overview.card.noConnectionReason")));
      reason.setId("environment-unavailable-" + name);
      reason.addClassName("lbui-text-secondary");
      card.add(new StatusChip(StatusChip.Kind.UNAVAILABLE), reason);
    }
    return card;
  }

  private Component protectedBadge(Pill rank) {
    Pill protectedPill = new Pill(getTranslation("overview.card.protected"), Pill.Kind.ERROR);
    Div pills = new Div(rank, protectedPill);
    pills.addClassName("lbui-pill-row");
    return pills;
  }

  /** Server time zone: the browser's zone is not known on the server without an extra round trip. */
  private String format(Instant instant) {
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(getLocale())
        .withZone(ZoneId.systemDefault())
        .format(instant);
  }
}
