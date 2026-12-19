package io.github.liquibaseui.app.view.firstlaunch;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Recent projects inside the workspace root, shown by their workspace-relative path. Hidden when
 * there are none. Clicking one opens it through the same path checks as the folder picker.
 */
class RecentProjectsList extends Composite<Div> {

  RecentProjectsList(List<Path> recentProjects, Function<Path, String> displayPath, Consumer<Path> onOpen) {
    Div root = getContent();
    root.setId("recent-projects");
    root.addClassName("lbui-first-launch-recent");
    H3 title = new H3(getTranslation("firstlaunch.recent.title"));
    title.addClassName("lbui-first-launch-recent-title");
    root.add(title);
    for (int index = 0; index < recentProjects.size(); index++) {
      Path project = recentProjects.get(index);
      Button open = new Button(displayPath.apply(project), event -> onOpen.accept(project));
      open.setId("recent-project-" + index);
      open.addThemeVariants(ButtonVariant.AURA_TERTIARY);
      root.add(open);
    }
    setVisible(!recentProjects.isEmpty());
  }
}
