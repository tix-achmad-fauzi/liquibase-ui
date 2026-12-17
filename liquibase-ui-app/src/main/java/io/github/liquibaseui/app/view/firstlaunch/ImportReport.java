package io.github.liquibaseui.app.view.firstlaunch;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.UnorderedList;
import io.github.liquibaseui.core.port.ProjectRepository;
import java.util.List;

/**
 * Outcome of a {@code liquibase.properties} import: which keys were skipped as secrets and which
 * are not supported. Only key names are shown, never values; nothing secret is imported.
 */
class ImportReport extends Composite<Card> {

  ImportReport(ProjectRepository.ImportResult result, Runnable onContinue) {
    Card card = getContent();
    card.setId("import-report");
    card.addClassName("lbui-first-launch-step");
    card.setTitle(getTranslation("firstlaunch.import.reportTitle", result.project().name()));
    card.add(section("import-secret-keys", "firstlaunch.import.secretKeys", result.skippedSecretKeys()));
    card.add(section("import-unsupported-keys", "firstlaunch.import.unsupportedKeys", result.unsupportedKeys()));
    Button proceed = new Button(getTranslation("firstlaunch.import.continue"), event -> onContinue.run());
    proceed.setId("import-continue");
    proceed.addThemeVariants(ButtonVariant.AURA_PRIMARY);
    card.addToFooter(proceed);
  }

  private Div section(String id, String headingKey, List<String> keys) {
    Div section = new Div(new Paragraph(getTranslation(headingKey, keys.size())));
    section.setId(id);
    if (!keys.isEmpty()) {
      UnorderedList list = new UnorderedList();
      keys.forEach(key -> list.add(new ListItem(key)));
      section.add(list);
    }
    return section;
  }
}
