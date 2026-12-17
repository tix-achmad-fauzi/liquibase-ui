package io.github.liquibaseui.app.view.settings;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import io.github.liquibaseui.app.service.ThemeService;
import io.github.liquibaseui.app.service.ThemeService.Theme;
import io.github.liquibaseui.app.ui.BackgroundTasks;

/**
 * Appearance, for every user: light or dark Aura color scheme. The choice is stored on the user's
 * own record (AC21) and applied to this page at once; new sessions pick it up at sign-in.
 */
class ThemeSection extends Composite<Card> {

  private final ThemeService themeService;
  private final BackgroundTasks backgroundTasks;
  private final String username;
  private final RadioButtonGroup<Theme> choice = new RadioButtonGroup<>();

  ThemeSection(ThemeService themeService, BackgroundTasks backgroundTasks, String username) {
    this.themeService = themeService;
    this.backgroundTasks = backgroundTasks;
    this.username = username;
    Card card = getContent();
    card.addClassNames("lbui-panel", "lbui-panel--padded");
    card.setId("settings-theme");
    card.setTitle(getTranslation("settings.appearance.title"));
    choice.setId("theme-choice");
    choice.setLabel(getTranslation("settings.theme"));
    choice.setItems(Theme.values());
    choice.setItemLabelGenerator(theme -> getTranslation("settings.theme." + theme.id()));
    choice.setEnabled(false);
    choice.addValueChangeListener(event -> {
      if (event.isFromClient() && event.getValue() != null) {
        change(event.getValue(), event.getOldValue());
      }
    });
    card.add(choice);
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    backgroundTasks.run(this, () -> themeService.themeOf(username), theme -> {
      choice.setValue(theme);
      choice.setEnabled(true);
    });
  }

  private void change(Theme theme, Theme previous) {
    backgroundTasks.run(this, () -> themeService.changeTheme(username, theme),
        saved -> getUI().ifPresent(ui -> ThemeService.apply(ui, saved)),
        () -> choice.setValue(previous));
  }
}
